package com.marvin.onboarding.rag.service;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.util.ChecksumUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChunkPersistanceService {

    private final DocumentChunkRepository documentChunkRepository;
    private final ChecksumUtil checksumUtil;

    public List<DocumentChunk> saveChunks(
            UUID documentId,
            String documentName,
            List<TextChunk> chunks) {

        List<DocumentChunk> chunksToSave = new ArrayList<>();

        // Calculate all incoming checksums
        Set<String> incomingChecksums = new HashSet<>();

        for (TextChunk chunk : chunks) {
            incomingChecksums.add(
                    checksumUtil.calculateCheckSum(chunk.content())
            );
        }

        // ONE DB call to fetch existing checksums globally
        Set<String> existingChecksums =
                documentChunkRepository.findExistingChecksums(
                        incomingChecksums
                );

        int index = 0;

        for (TextChunk chunk : chunks) {

            String chunkChecksum =
                    checksumUtil.calculateCheckSum(chunk.content());

            // Skip duplicate chunk
            if (existingChecksums.contains(chunkChecksum)) {
                log.info("Skipping duplicate chunk");
                continue;
            }

            DocumentChunk chunkEntity = new DocumentChunk(
                    documentId,
                    chunk.docVersion(),
                    index++,
                    chunk.content(),
                    chunkChecksum,
                    UUID.randomUUID(),
                    documentName
            );

            chunksToSave.add(chunkEntity);

            // Prevent duplicates inside same upload
            existingChecksums.add(chunkChecksum);
        }

        // Batch save unique chunks
        List<DocumentChunk> savedChunks =
                documentChunkRepository.saveAll(chunksToSave);

        log.info("Saved {} unique chunks", savedChunks.size());

        return savedChunks;
    }
}