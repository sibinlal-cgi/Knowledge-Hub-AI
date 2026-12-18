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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatServiceV2 {

    private final SemanticSearchService semanticSearchService;
    private final ContextBuilder contextBuilder;
    private final ILlmService llmService;
    private final ChatMessageRepository chatMessageRepository;
    private final UserRepository userRepository;
    private final ChatAttachmentResolverService chatAttachmentResolverService;
    private final ChatQueryReformulator chatQueryReformulator;
    private final BCryptPasswordEncoder passwordEncoder;

    private static final Set<String> GREETINGS = Set.of(
            "hi", "hello", "hey", "good morning", "good afternoon", "greetings", "hi there", "hello there"
    );

    @Transactional
    public ChatResponse chat(String username, String question) {
        try {
            validateUsername(username);
            validateQuestion(question);

            // Fetch User (created on first chat for clients like the Launchpad platform)
            User user = userRepository.findByUsername(username)
                    .orElseGet(() -> registerChatUser(username));

            // Fast-Path conversational greetings
            String normalizedQuestion = question.trim().toLowerCase().replaceAll("[^a-zA-Z ]", "");
            if (GREETINGS.contains(normalizedQuestion)) {
                log.info("Conversational greeting detected. Bypassing database search.");

                String answer = "Hello! I'm MARV1N's onboarding assistant. How can I help you today?";
                chatMessageRepository.save(new ChatMessage(user, "user", question));
                chatMessageRepository.save(new ChatMessage(user, "assistant", answer));

                return ChatResponse.builder()
                        .answer(answer)
                        .sources(Collections.emptyList())
                        .attachments(Collections.emptyList())
                        .build();
            }

            List<ChatMessage> chronologicalHistory = getChatHistory(user);

            // Build history-aware search query using our refactored reformulator
            String searchQuery = chatQueryReformulator.reformulate(question, chronologicalHistory);
            // Perform Semantic Search
            SemanticSearchResponse searchResponse = semanticSearchService.search(searchQuery);

            List<RetrievedChunk> rawChunks = searchResponse.getChunks();
            if (rawChunks == null || rawChunks.isEmpty()) {
                log.info("DEBUG-TRACE: Semantic Search returned 0 chunks.");
                return fallbackChatResponse();
            }

            // Build Context using ContextBuilder
            ContextResponse contextResponse = contextBuilder.buildContext(ContextRequest.builder()
                    .query(question)
                    .chunks(rawChunks)
                    .history(chronologicalHistory)
                    .build());

            List<RetrievedChunk> acceptedChunks = contextResponse.getAcceptedChunks();
            int acceptedSize = (acceptedChunks != null) ? acceptedChunks.size() : 0;
            log.info("DEBUG-TRACE: Accepted Chunks = {}", acceptedSize);

            // Guard check for empty accepted chunks
            if (acceptedChunks == null || acceptedChunks.isEmpty()) {
                log.info("DEBUG-TRACE: 0 accepted chunks. Bypassing attachment resolution. Returning empty attachments array.");
                
                LlmResponse llmResponse = llmService.generate(LlmRequest.builder()
                        .prompt(contextResponse.getPrompt())
                        .build());
                
                return ChatResponse.builder()
                        .answer(llmResponse.getAnswer())
                        .sources(Collections.emptyList())
                        .attachments(Collections.emptyList()) // Explicitly empty
                        .build();
            }

            // LLM Call
            LlmResponse llmResponse = llmService.generate(LlmRequest.builder()
                    .prompt(contextResponse.getPrompt())
                    .build());

            String answer = llmResponse.getAnswer();

            // Save to History
            chatMessageRepository.save(new ChatMessage(user, "user", question));
            chatMessageRepository.save(new ChatMessage(user, "assistant", answer));

            List<AttachmentDto> attachments = chatAttachmentResolverService.resolveAttachments(acceptedChunks, answer);
            List<String> sources = chatAttachmentResolverService.resolveSources(acceptedChunks, answer);

            return ChatResponse.builder()
                    .answer(answer)
                    .sources(sources)
                    .attachments(attachments)
                    .build();

        } catch (Exception ex) {
            log.error("Error in retrieving answer from Onboarding agent", ex);
            throw new CustomOnboardingException("Error in retrieving answer from Onboarding agent: " + ex.getMessage(), ex);
        }
    }

    @NotNull
    private List<ChatMessage> getChatHistory(User user) {
        List<ChatMessage> history = chatMessageRepository.findTop6ByUserOrderByTimestampDesc(user);
        List<ChatMessage> recentHistory = history.stream().limit(6).toList();
        List<ChatMessage> chronologicalHistory = new ArrayList<>(recentHistory);
        Collections.reverse(chronologicalHistory);
        return chronologicalHistory;
    }

    private ChatResponse fallbackChatResponse() {
        return ChatResponse.builder()
                .answer("I could not find relevant information in the onboarding documents.")
                .sources(Collections.emptyList())
                .attachments(Collections.emptyList())
                .build();
    }

    /**
     * Users arriving from external clients (e.g. the Launchpad platform) are registered on their first chat.
     * The password is a random hash nobody knows, so the account can't be used to log in.
     */
    private User registerChatUser(String username) {
        log.info("Creating chat user on first message: {}", username);
        String unusablePassword = passwordEncoder.encode(UUID.randomUUID().toString());
        return userRepository.save(new User(username, unusablePassword, "USER"));
    }

    private void validateUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username cant be empty");
        }
    }

    private void validateQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Query cant be empty");
        }
    }
}
