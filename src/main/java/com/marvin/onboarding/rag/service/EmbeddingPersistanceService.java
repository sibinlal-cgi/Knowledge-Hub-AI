package com.marvin.onboarding.rag.service;

import com.marvin.onboarding.config.EmbeddingProperties;
import com.marvin.onboarding.model.ChunkEmbedding;
import com.marvin.onboarding.repository.VectorEmbeddingsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmbeddingPersistanceService {

    private final EmbeddingProperties embeddingProperties;
    private final VectorEmbeddingsRepository vectorEmbeddingsRepository;

    public void batchPersist(List<ChunkEmbedding> chunkEmbeddings) {
        vectorEmbeddingsRepository.batchSave(
                chunkEmbeddings, 
                embeddingProperties.getModel(), 
                embeddingProperties.getProvider()
        );
    }

}
