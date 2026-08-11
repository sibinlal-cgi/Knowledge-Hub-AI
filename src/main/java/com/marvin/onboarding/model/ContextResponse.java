package com.marvin.onboarding.model;

import lombok.Builder;
import lombok.Data;
import java.util.List;

/**
 * Structured result containing both the final formatted prompt sent to the LLM,
 * and the deterministic list of retrieved chunks that were actually accepted.
 */
@Data
@Builder
public class ContextResponse {
    private String prompt;
    private List<RetrievedChunk> acceptedChunks;
}
