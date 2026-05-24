package com.marvin.onboarding.service.chat;

import com.marvin.onboarding.service.gemini.GeminiService;
import com.marvin.onboarding.entity.ChatMessage;
import com.marvin.onboarding.entity.User;
import com.marvin.onboarding.repository.ChatMessageRepository;
import com.marvin.onboarding.repository.UserRepository;
import com.marvin.onboarding.rag.embedding.EmbeddingService;
import com.marvin.onboarding.rag.retrieval.RetrieverService;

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

    @Autowired
    private ResponseCacheService responseCacheService;

    @Autowired
    private EmbeddingService embeddingService; // ← ADDED: needed for semantic cache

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
            return """
Hello! I'm here to help you with your onboarding.

You can:

1. **Know your application** - Know your application
2. **Contact Admin Team** - For urgent help or issues
3. **Get setup assistance** - GitHub, Docker, WSL, MFA, Environment

Reply with a number or just ask your question!""";
        }

        // =========================
        // APPLICATION-SPECIFIC QUERY HANDLER
        // =========================

        String userMsgLower = userMessage.trim().toLowerCase();

        if (userMsgLower.contains("portal") || userMsgLower.contains("safam") ||
                userMsgLower.contains("ecu") || userMsgLower.contains("release42") || userMsgLower.contains("teo")) {

            System.out.println("\nAPPLICATION QUERY DETECTED: " + userMessage);

            // ── Compute embedding ONCE for this question ──────────────────
            List<Double> queryEmbedding = computeEmbeddingSafely(userMessage);

            /**
             *
             * Commenting cache logic for now. Will add back after evaluation.

             // ── Check semantic cache first ─────────────────────────────────
             String cachedResponse = responseCacheService.getCachedResponse(userMessage, queryEmbedding);
             if (cachedResponse != null) {
             chatRepository.save(new ChatMessage(user, "USER", userMessage));
             chatRepository.save(new ChatMessage(user, "BOT", cachedResponse));
             return cachedResponse;
             }
             */

            // ── RAG Retrieval ──────────────────────────────────────────────
            String context = "";
            try {
                System.out.println("Retrieving documents for: " + userMessage);
                context = retrieverService.retrieve(userMessage, 3);
                System.out.println("Retrieved context length: " + context.length());
            } catch (Exception e) {
                System.out.println("RAG retrieval failed: " + e.getMessage());
            }

            String answer;

            if (context == null || context.trim().isEmpty()) {
                System.out.println("No context found - using hardcoded application info");

                // Keep your existing hardcoded fallbacks here
                // (removed for privacy — add them back as they were)
                if (userMsgLower.contains("portal")) {
                    answer = """
**PORTAL - Central Access Point**

PORTAL is the main entry point for accessing system42 services and tools.

**Key Features:**
• Single sign-on authentication
• Dashboard for all system42 applications
• User profile and settings management
• Quick access to frequently used services

**Getting Started:**
For detailed setup instructions and first login, please contact the admin team or check the documentation.

Would you like help with:
1. Setting up PORTAL access
2. Contacting the admin team
3. Exploring other applications""";
                } else if (userMsgLower.contains("safam")) {
                    answer = """
**SAFAM - Security and Financial Access Management**

SAFAM handles security credentials, permissions, and financial access control.

**Key Features:**
• User authentication and authorization
• Role-based access control
• Financial transaction management
• Security policy enforcement

**Getting Started:**
For setup instructions and access requests, please contact the admin team.

Would you like help with:
1. Requesting access
2. Contacting the admin team
3. Exploring other applications""";
                } else if (userMsgLower.contains("ecu")) {
                    answer = """
**ECU Manager - Enterprise Configuration and Utilities**

ECU Manager is your tool for managing enterprise configurations and utilities.

**Key Features:**
• Configuration management
• System utilities
• Enterprise settings
• Resource management

**Getting Started:**
For setup instructions and configuration help, please contact the admin team.

Would you like help with:
1. Configuring ECU Manager
2. Contacting the admin team
3. Exploring other applications""";
                } else if (userMsgLower.contains("release42")) {
                    answer = """
**Release42 - Release Management and Deployment**

Release42 manages application releases, deployments, and version control.

**Key Features:**
• Release scheduling
• Deployment automation
• Version management
• Release tracking

**Getting Started:**
For setup instructions and deployment help, please contact the admin team.

Would you like help with:
1. Getting started with releases
2. Contacting the admin team
3. Exploring other applications""";
                } else if (userMsgLower.contains("teo")) {
                    answer = """
**TEO - Enterprise Operations Platform**

TEO is the enterprise operations platform for system monitoring and management.

**Key Features:**
• System monitoring
• Operations management
• Performance tracking
• Alert management

**Getting Started:**
For setup instructions and operations guidance, please contact the admin team.

Would you like help with:
1. Setting up TEO
2. Contacting the admin team
3. Exploring other applications""";
                } else {
                    answer = """
**Application Information**

I don't have detailed documentation for this application at the moment.

**What you can do:**
1. **Contact Admin Team** - They can provide setup and usage guidance
2. **Ask a different application** - Try asking about PORTAL, SAFAM, ECU Manager, Release42, or TEO
3. **General help** - Ask about setup assistance or other onboarding topics

Would you like to contact the admin team for immediate assistance?""";
                }
            } else {
                System.out.println("Context found - using Gemini to answer");
                answer = geminiService.askQuestion(
                        userMessage,
                        context.trim(),
                        ""
                );
            }

            // ── Cache the response with embedding ─────────────────────────
            responseCacheService.cacheResponse(userMessage, answer, queryEmbedding);

            chatRepository.save(new ChatMessage(user, "USER", userMessage));
            chatRepository.save(new ChatMessage(user, "BOT", answer));

            return answer;
        }

        // =========================
        // NUMBERED SELECTION HANDLER
        // =========================

        String userMsg = userMessage.trim();
        if (userMsg.matches("^[1-3]$")) {
            int selection = Integer.parseInt(userMsg);

            if (selection == 1) {
                String applicationResponse = """
**system42 Applications Overview**

system42 has the following applications:

1. **PORTAL** - Central access point for all system42 services
2. **SAFAM** - Security and Financial Access Management
3. **ECU Manager** - Enterprise Configuration and Utilities Manager
4. **Release42** - Release management and deployment tool
5. **TEO** - Enterprise Operations platform

You can ask me about any of these applications to learn more!""";
                chatRepository.save(new ChatMessage(user, "USER", userMessage));
                chatRepository.save(new ChatMessage(user, "BOT", applicationResponse));
                return applicationResponse;
            }

            if (selection == 2) {
                String contactAdminResponse = """
**Contact Admin Team**

We're connecting you with the admin team for immediate assistance.

**How to reach them:**
1. **Email**: admin@company.com
2. **Slack Channel**: #onboarding-support
3. **Phone**: +1-XXX-XXX-XXXX (during business hours)
4. **Support Portal**: https://support.company.com

**What to include in your request:**
• Your name and employee ID
• Description of the issue
• Any relevant documentation or screenshots
• Your preferred contact method

The admin team typically responds within 1-2 hours during business hours.

Is there anything specific you'd like me to help document before you contact them?""";
                chatRepository.save(new ChatMessage(user, "USER", userMessage));
                chatRepository.save(new ChatMessage(user, "BOT", contactAdminResponse));
                return contactAdminResponse;
            }

            if (selection == 3) {
                String setupAssistanceResponse = "👋 I'm your technical onboarding assistant.<br><br>"
                        + "You can ask me about:<br>"
                        + "• GitHub access<br>"
                        + "• Docker installation<br>"
                        + "• WSL setup<br>"
                        + "• MFA configuration<br>"
                        + "• Project environment setup";
                chatRepository.save(new ChatMessage(user, "USER", userMessage));
                chatRepository.save(new ChatMessage(user, "BOT", setupAssistanceResponse));
                return setupAssistanceResponse;
            }

            String searchQuery = mapSelectionToQuery(selection);
            String context = "";
            try {
                context = retrieverService.retrieve(searchQuery, 3);
            } catch (Exception e) {
                System.out.println("RAG retrieval failed: " + e.getMessage());
            }

            String answer;
            if (context == null || context.trim().isEmpty()) {
                answer = geminiService.chatGeneral(searchQuery);
            } else {
                answer = geminiService.askQuestion(searchQuery, context.trim(), "");
            }

            chatRepository.save(new ChatMessage(user, "USER", userMessage));
            chatRepository.save(new ChatMessage(user, "BOT", answer));
            return answer;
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
        // GENERAL QUERY — SEMANTIC CACHE + RAG
        // =========================

        // ── Compute embedding ONCE for this question ──────────────────────
        // KEY CHANGE: embed the question here, pass to both cache and retriever
        // This means embedding is computed only ONCE per question (not twice)
        List<Double> queryEmbedding = computeEmbeddingSafely(userMessage);

        // ── Check semantic cache first ─────────────────────────────────────
        String cachedResponse = responseCacheService.getCachedResponse(userMessage, queryEmbedding);
        if (cachedResponse != null) {
            chatRepository.save(new ChatMessage(user, "USER", userMessage));
            chatRepository.save(new ChatMessage(user, "BOT", cachedResponse));
            return cachedResponse;
        }

        // ── RAG Retrieval ──────────────────────────────────────────────────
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
            System.out.println("No RAG context found → providing helpful fallback.");
            answer = """
**I'm having trouble finding documentation for your question.**

Would you like to contact the admin team for immediate help, or would you like to rephrase your question?""";
        } else {
            answer = geminiService.askQuestion(
                    userMessage,
                    context.trim(),
                    historyText.toString()
            );
        }

        // ── Cache the response with embedding ─────────────────────────────
        responseCacheService.cacheResponse(userMessage, answer, queryEmbedding);

        // =========================
        // SAVE CHAT
        // =========================

        chatRepository.save(new ChatMessage(user, "USER", userMessage));
        chatRepository.save(new ChatMessage(user, "BOT", answer));

        return answer;
    }

    /**
     * Safely compute embedding for a query.
     * Returns null if embedding fails — cache will skip semantic matching
     * and fall back to exact match only.
     */
    private List<Double> computeEmbeddingSafely(String text) {
        try {
            return embeddingService.embed(text);
        } catch (Exception e) {
            System.out.println("Could not compute embedding for cache: " + e.getMessage());
            return null;
        }
    }

    private boolean isGreeting(String message) {
        String msg = message.toLowerCase()
                .trim()
                .replaceAll("\\s+", " ")
                .replaceAll("[^a-z\\s]", "");

        if (msg.equals("hi") || msg.equals("hello") || msg.equals("hey")
                || msg.equals("good morning") || msg.equals("good afternoon")
                || msg.equals("good evening")) {
            return true;
        }

        String msgNoSpaces = msg.replaceAll("\\s+", "");
        return msgNoSpaces.equals("hi")
                || msgNoSpaces.equals("hello")
                || msgNoSpaces.equals("hey");
    }

    private String mapSelectionToQuery(int selection) {
        return switch (selection) {
            case 1 -> "Setup assistance and documentation";
            case 3 -> "Project setup and environment configuration";
            default -> "";
        };
    }
}