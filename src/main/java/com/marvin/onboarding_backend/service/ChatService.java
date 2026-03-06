package com.marvin.onboarding_backend.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;

@Service
public class ChatService {

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private DocumentService documentService;

    // Follow-up conversation memory (stores last 10 turns)
    private final Deque<String> memory = new ArrayDeque<>();

    public String getResponse(String userMessage) throws IOException {
        if (userMessage == null || userMessage.isBlank()) {
            throw new IOException("Empty user message");
        }

        // Retrieve top-k relevant passages from onboarding docs
        String context = documentService.getTopKRelevant(userMessage, 3);

        String answer;
        if (context == null || context.isBlank()) {
            // No relevant document content → fallback to general chat
            answer = geminiService.chatGeneral(userMessage);
        } else {
            // Include previous chat history in the question
            String history = String.join("\n", memory);
            answer = geminiService.askQuestionWithHistory(
                    userMessage,
                    context,
                    history
            );
        }

        // Save conversation turns
        addToMemory("User", userMessage);
        addToMemory("Bot", answer);

        return answer;
    }

    private void addToMemory(String role, String msg) {
        if (memory.size() >= 10) {
            memory.removeFirst();
        }
        memory.addLast(role + ": " + msg);
    }
}