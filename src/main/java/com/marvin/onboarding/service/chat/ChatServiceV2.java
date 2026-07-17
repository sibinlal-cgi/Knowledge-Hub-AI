package com.marvin.onboarding.service.chat;

import com.marvin.onboarding.entity.ChatMessage;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

            // Extract cited sources from LLM's answer to align images and citations
            Set<String> citedSources = new HashSet<>();
            Pattern sourcePattern = Pattern.compile("\\[source:\\s*(.*?)\\]", Pattern.CASE_INSENSITIVE);
            Matcher sourceMatcher = sourcePattern.matcher(answer);
            while (sourceMatcher.find()) {
                String sourcesList = sourceMatcher.group(1);
                if (sourcesList != null && !sourcesList.trim().equalsIgnoreCase("none")) {
                    String[] parts = sourcesList.split(",");
                    for (String part : parts) {
                        String trimmed = part.trim().toLowerCase();
                        if (!trimmed.isEmpty()) {
                            citedSources.add(trimmed);
                        }
                    }
                }
            }
            boolean hasCitations = !citedSources.isEmpty();
            boolean hasSourceTag = answer.toLowerCase().contains("[source:");
            log.info("DEBUG-TRACE: Parsed cited sources from LLM answer: hasCitations={}, citedSources={}", hasCitations, citedSources);

            // ── Deterministic, Context-Driven Attachment Resolution ───────────────────
            // Extract the authentic image UUIDs directly from the accepted chunks' text,
            // bypassing fragile query keyword matching and database join queries entirely.
            List<UUID> imageIds = new ArrayList<>();
            Pattern markerPattern = Pattern.compile("\\[IMG_LOC_ID:([a-fA-F0-9\\-]{36})\\]");

            for (RetrievedChunk chunk : acceptedChunks) {
                // If LLM cited specific sources, only extract images from those cited sources.
                // If LLM explicitly cited [source: none], do not attach any images.
                // If LLM completely failed to output a [source: ...] tag, fallback to all accepted chunks.
                if (hasCitations) {
                    if (!isSourceCited(chunk.getDocumentName(), citedSources)) {
                        continue;
                    }
                } else if (hasSourceTag) {
                    continue; // Explicit [source: none] -> skip attaching images
                }

                if (chunk.getContent() != null) {
                    Matcher matcher = markerPattern.matcher(chunk.getContent());
                    while (matcher.find()) {
                        try {
                            UUID imgId = UUID.fromString(matcher.group(1));
                            if (!imageIds.contains(imgId)) {
                                imageIds.add(imgId);
                            }
                        } catch (IllegalArgumentException e) {
                            // ignore invalid UUID formats
                        }
                    }
                }
            }

            log.info("DEBUG-TRACE: Extracted image IDs from accepted chunks: count = {}, IDs = {}", 
                    imageIds.size(), imageIds);

            if (!imageIds.isEmpty()) {
                List<DocumentImage> matchedImages = documentImageRepository.findAllById(imageIds);
                log.info("DEBUG-TRACE: DocumentImage metadata records loaded: count = {}", matchedImages.size());

                Map<UUID, DocumentImage> imageMap = matchedImages.stream()
                        .collect(Collectors.toMap(DocumentImage::getId, img -> img));

                for (UUID imgId : imageIds) {
                    DocumentImage img = imageMap.get(imgId);
                    if (img != null) {
                        log.info("DEBUG-TRACE: Mapping image ID {} | Match found", imgId);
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

            if (hasCitations) {
                sources = acceptedChunks.stream()
                        .map(RetrievedChunk::getDocumentName)
                        .filter(Objects::nonNull)
                        .filter(docName -> isSourceCited(docName, citedSources))
                        .distinct()
                        .collect(Collectors.toList());
            } else if (hasSourceTag) {
                sources = Collections.emptyList();
            } else {
                sources = acceptedChunks.stream()
                        .map(RetrievedChunk::getDocumentName)
                        .filter(Objects::nonNull)
                        .distinct()
                        .collect(Collectors.toList());
            }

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

    boolean isSourceCited(String docName, Set<String> citedSources) {
        if (docName == null || citedSources == null || citedSources.isEmpty()) {
            return false;
        }
        String normalizedDoc = docName.trim().toLowerCase();
        
        // Base name without extension (e.g., "images" for "images.docx")
        String docBase = normalizedDoc;
        if (normalizedDoc.contains(".")) {
            docBase = normalizedDoc.substring(0, normalizedDoc.lastIndexOf('.'));
        }

        for (String cited : citedSources) {
            String normalizedCited = cited.trim().toLowerCase();
            if (normalizedCited.isEmpty()) {
                continue;
            }

            // Base name of cited source (e.g., "images" if they cited "images.docx")
            String citedBase = normalizedCited;
            if (normalizedCited.contains(".")) {
                citedBase = normalizedCited.substring(0, normalizedCited.lastIndexOf('.'));
            }

            // Perform direct comparison, base name comparison, or containment checks
            if (normalizedDoc.equals(normalizedCited) || 
                docBase.equals(citedBase) ||
                normalizedDoc.contains(normalizedCited) ||
                normalizedCited.contains(normalizedDoc)) {
                return true;
            }
        }
        return false;
    }
}
