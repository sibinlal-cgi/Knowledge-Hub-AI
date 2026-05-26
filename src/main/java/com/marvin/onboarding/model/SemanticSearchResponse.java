package com.marvin.onboarding.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class SemanticSearchResponse {

    private String query;
    private List<RetrievedChunk> chunks;
}
