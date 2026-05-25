package com.marvin.onboarding.model;


import java.util.UUID;

public record ChunkEmbedding(
        String id,
        String chunkId,
        UUID documentId,
        float[] embedding,
        double score
) {
}