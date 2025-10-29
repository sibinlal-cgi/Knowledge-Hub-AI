package com.marvin.onboarding_backend.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
public class ChatService {

    @Autowired
    private OpenAIService openAIService;

    @Autowired
    private DocumentService documentService;

    public String getResponse(String userMessage) throws IOException {
        String context = documentService.getExtractedText();

        if (context == null || context.isBlank()) {
            throw new IOException("No onboarding documents found.");
        }

        return openAIService.askQuestion(userMessage, context);
    }
}
