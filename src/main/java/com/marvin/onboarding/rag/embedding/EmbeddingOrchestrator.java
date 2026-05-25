package com.marvin.onboarding.rag.embedding;

import com.marvin.onboarding.model.ChunkEmbedding;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.rag.service.EmbeddingPersistanceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmbeddingOrchestrator {

    private final EmbeddingServiceV2 embeddingServiceV2;
    private final EmbeddingPersistanceService embeddingPersistanceService;

    @Async
    public void processEmbeddingsAsync(String documentId, List<TextChunk> textChunks) {

        log.info("Starting async embedding for docId {}", documentId);
        List<ChunkEmbedding> embeddings = embeddingServiceV2.generateEmbeddings(textChunks);

        // persist emebeddings

    }
}
