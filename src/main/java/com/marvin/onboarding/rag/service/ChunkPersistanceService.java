package com.marvin.onboarding.rag.service;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.util.ChecksumUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChunkPersistanceService {

    private final DocumentChunkRepository documentChunkRepository;
    private final ChecksumUtil checksumUtil;

    public List<DocumentChunk> saveChunks(UUID documentId, String documentName, List<TextChunk> chunks) {
        List<DocumentChunk> savedChunkEntities = new ArrayList<>();
        int index = 0;
        for (TextChunk chunk : chunks) {
            String chunkHash = checksumUtil.calculateCheckSum(chunk.content());
            DocumentChunk chunkEntity = new DocumentChunk(
                    documentId, chunk.docVersion(), index++, chunk.content(), chunkHash, UUID.randomUUID(), documentName);
            try {
                // Todo:  find duplicates chunks and skip it
                documentChunkRepository.saveAndFlush(chunkEntity);
                savedChunkEntities.add(chunkEntity);
            } catch (Exception ex) {
                //skip the duplicate chunk,allow insertion of unique chunks.
                log.error("Error inserting chunk" + ex);
            }
        }
        return savedChunkEntities;
    }
}
