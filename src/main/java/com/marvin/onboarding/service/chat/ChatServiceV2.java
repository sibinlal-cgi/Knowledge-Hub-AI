package com.marvin.onboarding.service.chat;

import com.marvin.onboarding.model.*;
import com.marvin.onboarding.service.llm.ILlmService;
import com.marvin.onboarding.service.llm.LlmRequest;
import com.marvin.onboarding.service.llm.LlmResponse;
import com.marvin.onboarding.service.search.SemanticSearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatServiceV2 {

    private final SemanticSearchService semanticSearchService;
    private final ContextBuilder contextBuilder;
    private final ILlmService llmService;

    public String chat(String question) {
        String answer = "";
        try {
            validateQuestion(question);
            SemanticSearchResponse searchResponse = semanticSearchService.search(question);
            List<RetrievedChunk> chunks = searchResponse.getChunks();
            if (chunks == null || chunks.isEmpty()) {
                return fallbackResponse();
            }

            // build context
            ContextResponse contextResponse = contextBuilder.buildContext(ContextRequest.builder()
                    .query(question)
                    .chunks(chunks).build());

            // LLM call
            LlmResponse llmResponse = llmService.generate(LlmRequest.builder()
                    .prompt(contextResponse.getPrompt())
                    .build());

            return llmResponse.getAnswer();

        } catch (Exception ex) {
            log.error("Error in retrieving answer from Onboarding agent");
        }

        return answer;
    }

    private String fallbackResponse() {
        return "I could not find relevant information in the onboarding documents.";
    }

    private void validateQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Query cant be empty");
        }
    }


}
