package com.marvin.onboarding.rag.service;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.entity.DocumentImage;
import com.marvin.onboarding.entity.DocumentChunkImage;
import com.marvin.onboarding.model.ExtractedImage;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.repository.DocumentImageRepository;
import com.marvin.onboarding.repository.DocumentChunkImageRepository;
import com.marvin.onboarding.service.document.ImageStorageService;
import com.marvin.onboarding.util.ChecksumUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChunkPersistenceService {

    private final DocumentChunkRepository documentChunkRepository;
    private final DocumentImageRepository documentImageRepository;
    private final DocumentChunkImageRepository documentChunkImageRepository;
    private final ImageStorageService imageStorageService;
    private final ChecksumUtil checksumUtil;

    // Compiled regex pattern to locate transient coordinate markers in O(1)
    private static final Pattern MARKER_PATTERN = Pattern.compile("\\[IMG_LOC_ID:([a-fA-F0-9\\-]{36})\\]");

    @Transactional(rollbackFor = Exception.class)
    public List<DocumentChunk> saveChunksWithImages(
            UUID documentId, String documentName, List<TextChunk> chunks, List<ExtractedImage> extractedImages) {

        if (chunks == null || chunks.isEmpty()) {
            return Collections.emptyList();
        }

        // ── 1. Fast O(1) Image Lookup Preparation ───────────────────────────
        Map<UUID, ExtractedImage> imageLookupMap = new HashMap<>();
        Map<UUID, String> imageStoragePaths = new HashMap<>();

        if (extractedImages != null && !extractedImages.isEmpty()) {
            log.info("Persisting {} extracted images for document '{}'...", extractedImages.size(), documentName);
            for (ExtractedImage image : extractedImages) {
                imageLookupMap.put(image.getId(), image);
                try {
                    String imageChecksum = checksumUtil.sha256(image.getBytes());
                    Optional<DocumentImage> existingImage = documentImageRepository.findFirstByChecksum(imageChecksum);

                    DocumentImage imageEntity;
                    if (existingImage.isPresent()) {
                        log.info("Image checksum match found. Reusing storage path for duplicate image.");
                        imageEntity = DocumentImage.builder()
                                .id(UUID.randomUUID())
                                .documentId(documentId)
                                .documentName(documentName)
                                .version(chunks.get(0).docVersion())
                                .pageNumber(image.getPageNumber())
                                .imageIndex(image.getImageIndex())
                                .storagePath(existingImage.get().getStoragePath())
                                .mimeType(image.getMimeType())
                                .checksum(imageChecksum)
                                .createdAt(LocalDateTime.now())
                                .build();
                        imageStoragePaths.put(image.getId(), existingImage.get().getStoragePath());
                    } else {
                        String storagePath = imageStorageService.store(image.getId(), image.getBytes(), image.getMimeType());
                        imageEntity = DocumentImage.builder()
                                .id(image.getId())
                                .documentId(documentId)
                                .documentName(documentName)
                                .version(chunks.get(0).docVersion())
                                .pageNumber(image.getPageNumber())
                                .imageIndex(image.getImageIndex())
                                .storagePath(storagePath)
                                .mimeType(image.getMimeType())
                                .checksum(imageChecksum)
                                .createdAt(LocalDateTime.now())
                                .build();
                        imageStoragePaths.put(image.getId(), storagePath);
                    }

                    documentImageRepository.save(imageEntity);

                } catch (IOException e) {
                    log.error("Failed to store physical image payload during ingestion mapping step", e);
                }
            }
        }

        // ── 2. High-Performance Text Mapping & Coordinate Stripping ─────────
        List<DocumentChunk> chunksToSave = new ArrayList<>(chunks.size());
        Map<DocumentChunk, List<UUID>> chunkToImageMappings = new HashMap<>();
        
        DocumentChunk previousChunk = null;
        int index = 0;

        for (TextChunk tc : chunks) {
            String rawText = tc.content();
            List<UUID> mappedImageIdsInChunk = new ArrayList<>();

            // Perform single-pass Regex matching to find transient coordinates: O(C) complexity
            Matcher matcher = MARKER_PATTERN.matcher(rawText);
            while (matcher.find()) {
                try {
                    UUID imageId = UUID.fromString(matcher.group(1));
                    if (imageLookupMap.containsKey(imageId)) {
                        mappedImageIdsInChunk.add(imageId);
                    }
                } catch (IllegalArgumentException e) {
                    // Ignore non-UUID groups matches
                }
            }

            // Strip coordinate markers to verify if this chunk contains actual text
            String strippedText = rawText.replaceAll("\\[IMG_LOC_ID:[a-fA-F0-9\\-]{36}\\]", "").trim();
            strippedText = strippedText.replaceAll("\\n{3,}", "\n\n").trim();

            if (strippedText.isEmpty()) {
                // This is an empty/image-only page!
                if (!mappedImageIdsInChunk.isEmpty()) {
                    if (previousChunk != null) {
                        // 1. PROPAGATION: Append its image markers and IDs directly to the previous text chunk!
                        previousChunk.setChunkText(previousChunk.getChunkText() + "\n\n" + rawText);
                        
                        List<UUID> existingPrevMappings = chunkToImageMappings.computeIfAbsent(previousChunk, k -> new ArrayList<>());
                        for (UUID imgId : mappedImageIdsInChunk) {
                            if (!existingPrevMappings.contains(imgId)) {
                                existingPrevMappings.add(imgId);
                            }
                        }
                        log.info("RAG-SMART-ALIGN: Propagated Page-Break Image IDs {} back to previous Text Chunk ID {}.", mappedImageIdsInChunk, previousChunk.getId());
                    } else {
                        // 2. DEFENSIVE GUARD: First page is image-only (Cover page). Use a silent placeholder.
                        DocumentChunk coverChunk = new DocumentChunk(
                                documentId,
                                tc.docVersion(),
                                index++,
                                "[Visual Cover Page Illustration] \n\n" + rawText,
                                ChecksumUtil.calculateCheckSum("[Visual Cover Page Illustration]"),
                                UUID.randomUUID(),
                                documentName
                        );
                        chunksToSave.add(coverChunk);
                        chunkToImageMappings.put(coverChunk, mappedImageIdsInChunk);
                        previousChunk = coverChunk;
                    }
                }
                continue; // Skip creating a new separate empty chunk!
            }

            // Standard text-rich chunk processing
            String checksum = ChecksumUtil.calculateCheckSum(rawText);
            DocumentChunk documentChunk = new DocumentChunk(
                    documentId,
                    tc.docVersion(),
                    index++,
                    rawText,
                    checksum,
                    UUID.randomUUID(),
                    documentName
            );

            chunksToSave.add(documentChunk);
            if (!mappedImageIdsInChunk.isEmpty()) {
                chunkToImageMappings.put(documentChunk, mappedImageIdsInChunk);
            }
            previousChunk = documentChunk;
        }

        if (chunksToSave.isEmpty()) {
            log.info("No text chunks remaining after coordinate stripping for '{}'. Skipping.", documentName);
            return Collections.emptyList();
        }

        List<DocumentChunk> savedChunks = documentChunkRepository.saveAll(chunksToSave);
        log.info("Document '{}': saved {} text chunks.", documentName, savedChunks.size());

        // ── 3. Write relational mappings to document_chunk_images ───────────
        for (Map.Entry<DocumentChunk, List<UUID>> entry : chunkToImageMappings.entrySet()) {
            DocumentChunk savedChunk = entry.getKey();
            List<UUID> imageIds = entry.getValue();

            for (UUID imgId : imageIds) {
                DocumentChunkImage mapping = DocumentChunkImage.builder()
                        .id(new DocumentChunkImage.Id(savedChunk.getId(), imgId))
                        .build();
                documentChunkImageRepository.save(mapping);
                log.info("100% Deterministic Map: Image ID {} mapped to Chunk ID {}.", imgId, savedChunk.getId());
            }
        }

        return savedChunks;
    }

    @Transactional(rollbackFor = Exception.class)
    public List<DocumentChunk> saveChunks(UUID documentId, String documentName, List<TextChunk> chunks) {
        return saveChunksWithImages(documentId, documentName, chunks, Collections.emptyList());
    }
}
