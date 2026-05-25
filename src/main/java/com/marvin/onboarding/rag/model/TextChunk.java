package com.marvin.onboarding.rag.model;

import java.util.UUID;

public record TextChunk(String chunkId, UUID documentId, int chunkIndex, String content, Integer docVersion) {
}

