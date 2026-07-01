package com.marvin.onboarding.rag.reranking;

import com.marvin.onboarding.model.RetrievedChunk;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Enterprise-grade, in-memory BM25-based Hybrid Reranker.
 * Evaluates Stage-1 candidates using exact token boundaries, dynamic document length normalization,
 * and fuses normalized BM25 with normalized vector scores using Min-Max scaling.
 * 
 * Performance: O(N) allocation footprint, runs in < 2ms entirely in-memory.
 */
@Service("localHybridReranker")
@Slf4j
public class LocalHybridRerankingService implements IRerankingService {

    private static final double KEYWORD_WEIGHT = 0.4;
    private static final double VECTOR_WEIGHT = 0.6;

    // Standard BM25 Tuning Parameters
    private static final double K1 = 1.2;
    private static final double B = 0.75;

    // Helper holder to avoid repeated tokenization and GC thrashing
    private record TokenizedCandidate(
            RetrievedChunk original,
            List<String> tokens,
            double originalVectorScore
    ) {}

    @Override
    public List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates) {
        if (candidates == null || candidates.isEmpty() || query == null || query.isBlank()) {
            return candidates;
        }

        long startTime = System.nanoTime();

        // 1. Tokenize query into a List (retaining query term frequency)
        List<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) {
            return candidates; // fallback if query contains only stopwords
        }

        // 2. Pre-tokenize all candidate chunks ONCE (Single-pass parsing)
        List<TokenizedCandidate> tokenizedCandidates = candidates.stream()
                .map(c -> new TokenizedCandidate(c, tokenize(c.getContent()), c.getScore()))
                .toList();

        // 3. Compute dynamic average document length
        double avgDocLength = tokenizedCandidates.stream()
                .mapToInt(tc -> tc.tokens().size())
                .average()
                .orElse(150.0); // fallback if candidate pool is empty

        // 4. Calculate dynamic Inverse Document Frequency (IDF)
        Map<String, Double> idfs = calculateIDFs(queryTokens, tokenizedCandidates);

        // 5. Compute raw BM25 scores for all candidates
        Map<UUID, Double> rawBm25Scores = new HashMap<>();
        double maxBm25 = Double.NEGATIVE_INFINITY;
        double minBm25 = Double.POSITIVE_INFINITY;

        double maxVector = Double.NEGATIVE_INFINITY;
        double minVector = Double.POSITIVE_INFINITY;

        for (TokenizedCandidate tc : tokenizedCandidates) {
            double bm25Score = calculateBM25Score(tc.tokens(), queryTokens, idfs, avgDocLength);
            rawBm25Scores.put(tc.original().getChunkId(), bm25Score);

            // Track min/max for normalization
            maxBm25 = Math.max(maxBm25, bm25Score);
            minBm25 = Math.min(minBm25, bm25Score);

            maxVector = Math.max(maxVector, tc.originalVectorScore());
            minVector = Math.min(minVector, tc.originalVectorScore());
        }

        // 6. Normalize and fuse scores using Min-Max Normalization
        List<RetrievedChunk> reranked = new ArrayList<>();
        for (TokenizedCandidate tc : tokenizedCandidates) {
            double rawBm25 = rawBm25Scores.get(tc.original().getChunkId());
            double rawVector = tc.originalVectorScore();

            // Safe Min-Max Normalization (avoid divide-by-zero)
            double normBm25;
            if (maxBm25 == minBm25) {
                normBm25 = (maxBm25 > 0.0) ? 1.0 : 0.0;
            } else {
                normBm25 = (rawBm25 - minBm25) / (maxBm25 - minBm25);
            }

            double normVector = (maxVector == minVector) ? 1.0 : (rawVector - minVector) / (maxVector - minVector);

            double hybridScore = (normBm25 * KEYWORD_WEIGHT) + (normVector * VECTOR_WEIGHT);

            reranked.add(RetrievedChunk.builder()
                    .chunkId(tc.original().getChunkId())
                    .documentId(tc.original().getDocumentId())
                    .content(tc.original().getContent())
                    .score(hybridScore)
                    .documentName(tc.original().getDocumentName())
                    .firstStageScore(tc.original().getFirstStageScore() != null ? tc.original().getFirstStageScore() : tc.original().getScore())
                    .build());
        }

        // 7. Sort descending by hybrid score
        reranked.sort(Comparator.comparingDouble(RetrievedChunk::getScore).reversed());

        long durationMs = (System.nanoTime() - startTime) / 1_000_000;
        log.info("Optimized hybrid reranking completed in {} ms for {} candidates", durationMs, candidates.size());

        return reranked;
    }

    private List<String> tokenize(String text) {
        if (text == null || text.isBlank()) return Collections.emptyList();
        
        // Lowercase, strip non-alphanumeric, split by whitespaces
        String[] rawTokens = text.toLowerCase()
                .replaceAll("[^a-zA-Z0-9\\s]", " ")
                .split("\\s+");
                
        Set<String> stopWords = Set.of(
            "the", "a", "an", "and", "or", "but", "is", "are", "was", "were", 
            "to", "of", "in", "for", "on", "with", "at", "by", "from", "as",
            "what", "where", "when", "why", "how", "which", "can", "could", 
            "would", "should", "please", "do", "does", "did", "this", "that"
        );
        
        return Arrays.stream(rawTokens)
                .filter(token -> token.length() > 1 && !stopWords.contains(token))
                .collect(Collectors.toList());
    }

    private Map<String, Double> calculateIDFs(List<String> queryTokens, List<TokenizedCandidate> candidates) {
        Map<String, Double> idfs = new HashMap<>();
        int N = candidates.size();

        for (String token : queryTokens) {
            if (idfs.containsKey(token)) continue; // compute each token's IDF once

            // Count candidate documents containing the exact token (word match)
            long docCountWithToken = candidates.stream()
                    .filter(tc -> tc.tokens().contains(token))
                    .count();

            // BM25 IDF formula with smoothing
            double idf = Math.log(1.0 + (N - docCountWithToken + 0.5) / (docCountWithToken + 0.5));
            idfs.put(token, Math.max(0.0001, idf));
        }
        return idfs;
    }

    private double calculateBM25Score(List<String> docTokens, List<String> queryTokens, Map<String, Double> idfs, double avgDocLength) {
        double score = 0.0;
        double docLength = docTokens.size();

        // 1. Compute term frequencies (TF) of the document's tokens
        Map<String, Long> docTfs = docTokens.stream()
                .collect(Collectors.groupingBy(token -> token, Collectors.counting()));

        // 2. Compute BM25 sum for matching query tokens
        for (String token : queryTokens) {
            long tf = docTfs.getOrDefault(token, 0L);
            if (tf > 0) {
                double idf = idfs.getOrDefault(token, 1.0);
                // Standard BM25 term scoring with saturation (K1) and length normalization (B)
                double termScore = idf * ((tf * (K1 + 1)) / (tf + K1 * (1.0 - B + B * (docLength / avgDocLength))));
                score += termScore;
            }
        }
        
        return score;
    }
}
