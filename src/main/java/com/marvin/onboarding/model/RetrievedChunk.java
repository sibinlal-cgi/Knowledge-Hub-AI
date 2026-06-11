package com.marvin.onboarding.model;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class RetrievedChunk {

    private UUID chunkId;
    private UUID documentId;
    private String documentName;
    private String content;
    private double score;
    private Double firstStageScore; // Preserved original Stage-1 retrieval score
}
