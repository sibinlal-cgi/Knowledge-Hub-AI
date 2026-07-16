package com.marvin.onboarding.service.chat;

import com.marvin.onboarding.entity.ChatMessage;
import com.marvin.onboarding.entity.User;
import com.marvin.onboarding.entity.DocumentImage;
import com.marvin.onboarding.exception.CustomOnboardingException;
import com.marvin.onboarding.model.*;
import com.marvin.onboarding.repository.ChatMessageRepository;
import com.marvin.onboarding.repository.UserRepository;
import com.marvin.onboarding.repository.DocumentImageRepository;
import com.marvin.onboarding.repository.DocumentChunkImageRepository;
import com.marvin.onboarding.service.llm.ILlmService;
import com.marvin.onboarding.service.llm.LlmRequest;
import com.marvin.onboarding.service.llm.LlmResponse;
import com.marvin.onboarding.service.search.SemanticSearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatServiceV2 {

    private final SemanticSearchService semanticSearchService;
    private final ContextBuilder contextBuilder;
    private final ILlmService llmService;
    private final ChatMessageRepository chatMessageRepository;
    private final UserRepository userRepository;
    private final DocumentImageRepository documentImageRepository;
    private final DocumentChunkImageRepository documentChunkImageRepository;

    private static final Set<String> GREETINGS = Set.of(
            "hi", "hello", "hey", "good morning", "good afternoon", "greetings", "hi there", "hello there"
    );

    @Transactional
    public ChatResponse chat(String username, String question) {
        try {
            validateQuestion(question);

            // Fetch User
            User user = userRepository.findByUsername(username)
                    .orElseThrow(() -> new CustomOnboardingException("User not found: " + username));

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

            // Build history-aware search query
            String searchQuery = buildSearchQuery(question, chronologicalHistory);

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

            // Attachment Resolution Trace
            List<AttachmentDto> attachments = new ArrayList<>();
            List<String> sources = new ArrayList<>();

            // ── Clean Precision Enhancement ───────────────────────────────────────────
            // If the user's question does not reference illustrations, diagrams, or images,
            // we skip attachment lookups to ensure unrelated images are never returned.
            String normalizedQuery = question.toLowerCase();
            boolean userRequestedVisual = normalizedQuery.contains("diagram") || 
                                          normalizedQuery.contains("architecture") || 
                                          normalizedQuery.contains("screenshot") || 
                                          normalizedQuery.contains("flowchart") || 
                                          normalizedQuery.contains("image") || 
                                          normalizedQuery.contains("illustration") || 
                                          normalizedQuery.contains("workflow") || 
                                          normalizedQuery.contains("show") || 
                                          normalizedQuery.contains("view");

            if (userRequestedVisual) {
                List<UUID> acceptedChunkIds = acceptedChunks.stream()
                        .map(RetrievedChunk::getChunkId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList());

                log.info("DEBUG-TRACE: Resolving attachments from chunk IDs: {}", acceptedChunkIds);

                if (!acceptedChunkIds.isEmpty()) {
                    List<UUID> imageIds = documentChunkImageRepository.findImageIdsByChunkIds(acceptedChunkIds);
                    log.info("DEBUG-TRACE: DocumentChunkImage rows returned from repo: count = {}, mapped image IDs = {}", 
                            imageIds.size(), imageIds);

                    if (!imageIds.isEmpty()) {
                        List<DocumentImage> matchedImages = documentImageRepository.findAllById(imageIds);
                        log.info("DEBUG-TRACE: DocumentImage metadata records loaded: count = {}", matchedImages.size());

                        Set<UUID> uniqueImageIds = new LinkedHashSet<>(imageIds);
                        Map<UUID, DocumentImage> imageMap = matchedImages.stream()
                                .collect(Collectors.toMap(DocumentImage::getId, img -> img));

                        for (UUID imgId : uniqueImageIds) {
                            DocumentImage img = imageMap.get(imgId);
                            if (img != null) {
                                log.info("DEBUG-TRACE: Mapping image ID {} | Associated Chunk ID: Match found", imgId);
                                attachments.add(AttachmentDto.builder()
                                        .id(img.getId())
                                        .type("IMAGE")
                                        .title(img.getDocumentName() + " - Page " + (img.getPageNumber() > 0 ? img.getPageNumber() : "Inline"))
                                        .url("/api/images/" + img.getId())
                                        .mimeType(img.getMimeType())
                                        .sourceDocument(img.getDocumentName())
                                        .pageNumber(img.getPageNumber())
                                        .build());
                            }
                        }
                    }
                }
            } else {
                log.info("Conversational query does not request visual assets. Skipping attachment lookup.");
            }

            sources = acceptedChunks.stream()
                    .map(RetrievedChunk::getDocumentName)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());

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

    private void validateQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Query cant be empty");
        }
    }

    private String buildSearchQuery(String question, List<ChatMessage> history) {
        if (history == null || history.isEmpty()) {
            return question;
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatMessage msg = history.get(i);
            if ("user".equalsIgnoreCase(msg.getRole())) {
                return msg.getMessage() + " " + question;
            }
        }
        return question;
    }
}
