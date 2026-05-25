package com.marvin.onboarding.model;


import java.util.UUID;

public record ChunkEmbedding(
        UUID id,
        UUID chunkId,
        UUID documentId,
        float[] embedding,
        double score
) {
}