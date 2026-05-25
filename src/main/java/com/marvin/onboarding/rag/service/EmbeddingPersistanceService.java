package com.marvin.onboarding.rag.service;

import com.marvin.onboarding.model.ChunkEmbedding;
import com.marvin.onboarding.repository.VectorDocumentRepository;
import com.marvin.onboarding.repository.VectorEmbeddingsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmbeddingPersistanceService {

    @Value("${gemini.embedding.model}")
    private String model;

    @Value("${embeddings.provider}")
    private String provider;

    private final VectorEmbeddingsRepository vectorEmbeddingsRepository;

    public void batchPersist(List<ChunkEmbedding> chunkEmbeddings) {
        vectorEmbeddingsRepository.batchSave(chunkEmbeddings, model, provider);
    }

}
