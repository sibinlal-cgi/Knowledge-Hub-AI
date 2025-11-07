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
        if (userMessage == null || userMessage.isBlank()) {
            throw new IOException("Empty user message");
        }

        // Retrieve top-k relevant passages from onboarding docs
        String context = documentService.getTopKRelevant(userMessage, 3);

        if (context == null || context.isBlank()) {
            throw new IOException("No onboarding documents found or no relevant passages.");
        }

        // Send the user question + the retrieved context to OpenAIService
        return openAIService.askQuestion(userMessage, context);
    }
}
