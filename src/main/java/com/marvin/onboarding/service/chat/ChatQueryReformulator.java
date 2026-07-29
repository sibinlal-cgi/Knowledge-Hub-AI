package com.marvin.onboarding.service.chat;

import com.marvin.onboarding.entity.ChatMessage;
import com.marvin.onboarding.service.llm.ILlmService;
import com.marvin.onboarding.service.llm.LlmRequest;
import com.marvin.onboarding.service.llm.LlmResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Specialized enterprise service responsible for conversational query reformulation.
 *
 * Single Responsibility Principle (SRP):
 * Decouples prompt engineering, history formatting, and LLM query-rewriting logic
 * from the main Chat Orchestration service (ChatServiceV2).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ChatQueryReformulator {

    private final ILlmService llmService;

    /**
     * Examines chat history and reformulates the current follow-up question
     * into a standalone search query suitable for semantic vector search.
     *
     * @param question the user's raw input message
     * @param history the chronological list of recent chat logs
     * @return a self-contained rewritten query, or the original question as fallback
     */
    public String reformulate(String question, List<ChatMessage> history) {
        if (history == null || history.isEmpty()) {
            return question;
        }

        // Format conversational logs for context injection
        StringBuilder historyStr = new StringBuilder();
        for (ChatMessage msg : history) {
            String role = msg.getRole() != null ? msg.getRole().toUpperCase() : "UNKNOWN";
            historyStr.append(role).append(": ").append(msg.getMessage()).append("\n");
        }

        String prompt = """
                Given the following conversation history and a latest user question, determine if the latest question is a follow-up or references previous context.
                If it is a follow-up, reformulate it into a standalone question that can be understood without the conversation history.
                If it is a new, unrelated topic or is already self-contained, return the latest user question exactly as-is.
                
                Do not answer the question. Only output the standalone query.
                Do not add any explanations, preambles, or labels.
                
                CONVERSATION HISTORY:
                %s
                
                LATEST USER QUESTION:
                %s
                
                STANDALONE QUESTION:
                """.formatted(historyStr.toString(), question);

        try {
            log.info("Requesting conversational query reformulation from LLM...");
            LlmResponse response = llmService.generate(LlmRequest.builder()
                    .prompt(prompt)
                    .build());

            if (response != null && response.getAnswer() != null && !response.getAnswer().isBlank()) {
                String rewritten = response.getAnswer().trim();
                log.info("Query reformulation completed. Original: '{}' | Standalone: '{}'", question, rewritten);
                return rewritten;
            }
        } catch (Exception e) {
            log.warn("Failed to reformulate query using LLM, falling back to original text.", e);
        }

        return question;
    }
}
