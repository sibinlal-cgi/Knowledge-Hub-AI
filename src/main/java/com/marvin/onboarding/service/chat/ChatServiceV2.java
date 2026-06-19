package com.marvin.onboarding.service.chat;

import com.marvin.onboarding.entity.ChatMessage;
import com.marvin.onboarding.entity.User;
import com.marvin.onboarding.exception.CustomOnboardingException;
import com.marvin.onboarding.model.*;
import com.marvin.onboarding.repository.ChatMessageRepository;
import com.marvin.onboarding.repository.UserRepository;
import com.marvin.onboarding.service.llm.ILlmService;
import com.marvin.onboarding.service.llm.LlmRequest;
import com.marvin.onboarding.service.llm.LlmResponse;
import com.marvin.onboarding.service.search.SemanticSearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatServiceV2 {

    private final SemanticSearchService semanticSearchService;
    private final ContextBuilder contextBuilder;
    private final ILlmService llmService;
    private final ChatMessageRepository chatMessageRepository;
    private final UserRepository userRepository;

    @Transactional
    public String chat(String username, String question) {
        try {
            validateQuestion(question);

            // Fetch User
            User user = userRepository.findByUsername(username)
                    .orElseThrow(() -> new CustomOnboardingException("User not found: " + username));

            List<ChatMessage> chronologicalHistory = getChatHistory(user);

            // Build history-aware search query
            String searchQuery = buildSearchQuery(question, chronologicalHistory);

            // Perform Semantic Search
            SemanticSearchResponse searchResponse = semanticSearchService.search(searchQuery);

            List<RetrievedChunk> chunks = searchResponse.getChunks();
            if (chunks == null || chunks.isEmpty()) {
                return fallbackResponse();
            }

            // Build Context with History
            ContextResponse contextResponse = contextBuilder.buildContext(ContextRequest.builder()
                    .query(question)
                    .chunks(chunks)
                    .history(chronologicalHistory)
                    .build());

            // LLM Call
            LlmResponse llmResponse = llmService.generate(LlmRequest.builder()
                    .prompt(contextResponse.getPrompt())
                    .build());

            String answer = llmResponse.getAnswer();

            // Save new messages to History
            chatMessageRepository.save(new ChatMessage(user, "user", question));
            chatMessageRepository.save(new ChatMessage(user, "assistant", answer));

            return answer;

        } catch (Exception ex) {
            log.error("Error in retrieving answer from Onboarding agent", ex);
            throw new CustomOnboardingException("Error in retrieving answer from Onboarding agent");
        }
    }

    @NotNull
    private List<ChatMessage> getChatHistory(User user) {
        // Fetch Chat History (Top 6 = Last 3 user/assistant turns)
        List<ChatMessage> history = chatMessageRepository.findTop6ByUserOrderByTimestampDesc(user);
        List<ChatMessage> recentHistory = history.stream().limit(6).toList();
        // Reverse so oldest is first in the prompt
        List<ChatMessage> chronologicalHistory = new ArrayList<>(recentHistory);
        Collections.reverse(chronologicalHistory);
        return chronologicalHistory;
    }

    private String fallbackResponse() {
        return "I could not find relevant information in the onboarding documents.";
    }

    private void validateQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Query cant be empty");
        }
    }

    private String buildSearchQuery(String question, List<ChatMessage> history) {

        if (history == null || history.isEmpty()) {
            return question;
        }

        // Pick latest user message from history
        for (int i = history.size() - 1; i >= 0; i--) {

            ChatMessage msg = history.get(i);

            if ("user".equalsIgnoreCase(msg.getRole())) {

                return msg.getMessage() + " " + question;
            }
        }

        return question;
    }
}
