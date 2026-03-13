package com.marvin.onboarding_backend.service;

import com.marvin.onboarding_backend.model.ChatMessage;
import com.marvin.onboarding_backend.model.User;
import com.marvin.onboarding_backend.repository.ChatMessageRepository;
import com.marvin.onboarding_backend.repository.UserRepository;
import com.marvin.onboarding_backend.rag.retrieval.RetrieverService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

@Service
public class ChatService {

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ChatMessageRepository chatRepository;

    @Autowired
    private RetrieverService retrieverService;

    public String getResponse(String username, String userMessage) throws IOException {

        if (userMessage == null || userMessage.isBlank()) {
            throw new IOException("Empty message");
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IOException("User not found"));

        // =========================
        // GREETING DETECTION
        // =========================

        if (isGreeting(userMessage)) {

            return "👋 Hello! I'm your onboarding assistant.\n\n"
                    + "You can ask me about:\n"
                    + "• GitHub access\n"
                    + "• Docker installation\n"
                    + "• WSL setup\n"
                    + "• MFA configuration\n"
                    + "• Project environment setup";
        }

        // =========================
        // FETCH CHAT HISTORY
        // =========================

        List<ChatMessage> history =
                chatRepository.findTop10ByUserOrderByTimestampDesc(user);

        Collections.reverse(history);

        StringBuilder historyText = new StringBuilder();

        for (ChatMessage m : history) {

            historyText.append(m.getRole())
                    .append(": ")
                    .append(m.getMessage())
                    .append("\n");
        }

        // =========================
        // RAG RETRIEVAL
        // =========================

        String context = "";

        try {

            context = retrieverService.retrieve(userMessage, 3);

        } catch (Exception e) {

            System.out.println("RAG retrieval failed: " + e.getMessage());
        }

        String answer;

        // =========================
        // FALLBACK TO GENERAL CHAT
        // =========================

        if (context == null || context.trim().isEmpty()) {

            System.out.println("No RAG context found → using Gemini general chat.");

            answer = geminiService.chatGeneral(userMessage);

        } else {

            answer = geminiService.askQuestion(
                    userMessage,
                    context.trim(),
                    historyText.toString()
            );
        }

        // =========================
        // SAVE CHAT
        // =========================

        chatRepository.save(new ChatMessage(user, "USER", userMessage));
        chatRepository.save(new ChatMessage(user, "BOT", answer));

        return answer;
    }

    private boolean isGreeting(String message) {

        String msg = message.toLowerCase().trim();

        return msg.equals("hi")
                || msg.equals("hello")
                || msg.equals("hey")
                || msg.equals("good morning")
                || msg.equals("good afternoon")
                || msg.equals("good evening");
    }
}