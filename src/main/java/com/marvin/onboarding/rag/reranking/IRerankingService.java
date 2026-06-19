package com.marvin.onboarding.rag.reranking;

import com.marvin.onboarding.model.RetrievedChunk;
import java.util.List;

/**
 * Interface contract for reranking search results.
 * This decouples the search orchestration from the specific reranking algorithm.
 */
public interface IRerankingService {
    /**
     * Re-scores and re-orders candidate chunks based on their precise relevance to the query.
     * 
     * @param query The user's search query.
     * @param candidates The preliminary search results retrieved from Stage 1.
     * @return A list of chunks, sorted by relevance score in descending order.
     */
    List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates);
}
