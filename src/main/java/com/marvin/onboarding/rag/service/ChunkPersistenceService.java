package com.marvin.onboarding.rag.service;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.util.ChecksumUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChunkPersistenceService {

    private final DocumentChunkRepository documentChunkRepository;
    private final ChecksumUtil checksumUtil;

    @Transactional
    public List<DocumentChunk> saveChunks(UUID documentId, String documentName, List<TextChunk> chunks) {

        if (chunks == null || chunks.isEmpty()) {
            return Collections.emptyList();
        }

        Map<TextChunk, String> chunkChecksums = new LinkedHashMap<>(chunks.size());
        Set<String> incomingChecksums = new HashSet<>(chunks.size());

        for (TextChunk chunk : chunks) {
            String checksum = ChecksumUtil.calculateCheckSum(chunk.content());
            chunkChecksums.put(chunk, checksum);
            incomingChecksums.add(checksum);
        }

        // Single DB query
        Set<String> existingChecksums = documentChunkRepository.findExistingChecksums(incomingChecksums);

        List<DocumentChunk> chunksToSave = new ArrayList<>(chunks.size());
        int index = 0;
        int skippedDuplicates = 0;

        for (Map.Entry<TextChunk, String> entry : chunkChecksums.entrySet()) {
            TextChunk chunk = entry.getKey();
            String checksum = entry.getValue();
            if (existingChecksums.contains(checksum)) {
                skippedDuplicates++;
                continue;
            }
            chunksToSave.add(new DocumentChunk(
                            documentId,
                            chunk.docVersion(),
                            index++,
                            chunk.content(),
                            checksum,
                            UUID.randomUUID(),
                            documentName
                    )
            );

            // Prevent duplicates within same upload
            existingChecksums.add(checksum);
        }

        if (chunksToSave.isEmpty()) {
            log.info("No new chunks found for document '{}'. Skipped {} duplicates.", documentName, skippedDuplicates);
            return Collections.emptyList();
        }

        List<DocumentChunk> savedChunks = documentChunkRepository.saveAll(chunksToSave);

        log.info("Document '{}': saved {} chunks, skipped {} duplicates",
                documentName, savedChunks.size(), skippedDuplicates);
        return savedChunks;
    }
}