package com.marvin.onboarding.service.chat;

import com.marvin.onboarding.service.search.SemanticSearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatServiceV2 {

    private final SemanticSearchService semanticSearchService;

    public String chat(String question) {
        String answer = "";
        try {
            validateQuestion(question);

        } catch (Exception ex) {
            log.error("Error in retrieving answer from Onboarding agent");
        }

        return answer;
    }

    private void validateQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Query cant be empty");
        }
    }


}
