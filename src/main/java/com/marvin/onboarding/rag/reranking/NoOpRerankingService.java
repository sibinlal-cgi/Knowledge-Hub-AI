package com.marvin.onboarding.rag.reranking;

import com.marvin.onboarding.model.RetrievedChunk;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * A pass-through implementation of IRerankingService that bypasses reranking completely.
 * It returns candidate chunks as-is (sorted by their initial Stage 1 vector search scores).
 */
@Service("noOpRerankingService")
public class NoOpRerankingService implements IRerankingService {

    @Override
    public List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates) {
        // Return candidate pool without any modification (Stage 1 ranking preserved)
        return candidates;
    }
}
