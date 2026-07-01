package com.marvin.onboarding.rag.embedding;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.model.ChunkEmbedding;
import com.marvin.onboarding.model.DocumentStatus;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.rag.service.EmbeddingPersistanceService;
import com.marvin.onboarding.service.document.DocumentStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmbeddingOrchestrator {

    private final EmbeddingServiceV2 embeddingServiceV2;
    private final EmbeddingPersistanceService embeddingPersistanceService;
    private final DocumentStatusService documentStatusService;

    @Async
    public void processEmbeddingsAsync(UUID documentId, List<DocumentChunk> textChunks) {
        try {
            log.info("Starting async embedding for docId {}", documentId);
            List<ChunkEmbedding> embeddings = embeddingServiceV2.generateEmbeddings(textChunks);
            embeddingPersistanceService.batchPersist(embeddings);
            log.info("Completed embedding persistence for docId = {}, Count={}", documentId, embeddings.size());
        } catch (Exception ex) {
            log.error("Document embedding failed.", ex);
            if (documentId != null) documentStatusService.updateDocumentStatus(documentId, DocumentStatus.FAILED);
        }
    }
}
