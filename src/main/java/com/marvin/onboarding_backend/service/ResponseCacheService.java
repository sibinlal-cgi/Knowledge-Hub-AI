package com.marvin.onboarding_backend.service;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Response cache using SEMANTIC similarity instead of string (Jaro-Winkler) similarity.
 *
 * THE PROBLEM WITH OLD APPROACH (Jaro-Winkler):
 * "How to do WSL" vs "How to do github whitelisting"
 * → Jaro-Winkler: 78% similar (both start with "How to do") → WRONG CACHE HIT ❌
 * → These are completely different questions!
 *
 * "RFA" vs "MFA"
 * → Jaro-Winkler: 90% similar (one letter different) → WRONG CACHE HIT ❌
 *
 * THE FIX (Semantic similarity):
 * We store the embedding (3072 numbers) of each cached question.
 * To find a cache hit, we compare the new question's embedding
 * against cached question embeddings using cosine similarity.
 * Same MEANING = similar numbers = cache hit ✅
 *
 * "How to do WSL" vs "How to do github whitelisting"
 * → Cosine similarity: 0.31 (different meaning) → NO cache hit ✅
 *
 * "How to install WSL" vs "WSL installation steps"
 * → Cosine similarity: 0.89 (same meaning) → cache hit ✅
 */
@Service
public class ResponseCacheService {

    // Cache entry — stores question, answer, AND the question's embedding
    private static class CacheEntry {
        String query;
        String response;
        List<Double> queryEmbedding;  // ← KEY ADDITION: store embedding for semantic matching
        long timestamp;
        int hitCount;

        CacheEntry(String query, String response, List<Double> queryEmbedding) {
            this.query = query;
            this.response = response;
            this.queryEmbedding = queryEmbedding;
            this.timestamp = System.currentTimeMillis();
            this.hitCount = 0;
        }
    }

    private final Map<String, CacheEntry> responseCache = new ConcurrentHashMap<>();

    // Configuration
    private final long CACHE_TTL_MS = 24 * 60 * 60 * 1000; // 24 hours
    private final int MAX_CACHE_SIZE = 1000;

    /**
     * Semantic similarity threshold for cache hits.
     *
     * OLD value was 0.75 (Jaro-Winkler string similarity)
     * NEW value is 0.85 (cosine semantic similarity)
     *
     * Why higher? Because semantic similarity is more meaningful.
     * 0.85 means the questions are genuinely asking the same thing.
     * Lower than 0.85 means they might be related but different questions.
     *
     * You can tune this:
     * 0.90 = very strict, almost identical questions only
     * 0.85 = strict, same question worded differently ✅ (recommended)
     * 0.75 = loose, related questions (may cause wrong hits)
     */
    private static final double SEMANTIC_SIMILARITY_THRESHOLD = 0.85;

    /**
     * Get cached response using SEMANTIC similarity.
     *
     * @param query          the user's question
     * @param queryEmbedding the embedding of the question (already computed by EmbeddingService)
     */
    public String getCachedResponse(String query, List<Double> queryEmbedding) {
        String normalizedQuery = normalizeQuery(query);

        // Level 1: Exact string match (fast, no embedding comparison needed)
        CacheEntry directMatch = responseCache.get(normalizedQuery);
        if (directMatch != null && !isExpired(directMatch)) {
            directMatch.hitCount++;
            System.out.println("✅ Cache HIT (exact): " + query
                    + " | Hit count: " + directMatch.hitCount);
            return directMatch.response;
        }

        // Level 2: Semantic similarity match using embeddings
        // Only runs if we have a valid embedding
        if (queryEmbedding != null && !queryEmbedding.isEmpty()) {
            Optional<CacheEntry> semanticMatch = findSemanticallySimilar(queryEmbedding);
            if (semanticMatch.isPresent()) {
                CacheEntry entry = semanticMatch.get();
                entry.hitCount++;
                System.out.println("✅ Cache HIT (semantic): \"" + query
                        + "\" | Similar to: \"" + entry.query
                        + "\" | Hit count: " + entry.hitCount);
                return entry.response;
            }
        }

        System.out.println("❌ Cache MISS: " + query);
        return null; // cache miss
    }

    /**
     * Store response in cache WITH the query embedding.
     *
     * @param query          the user's question
     * @param response       the answer from Gemini
     * @param queryEmbedding the embedding of the question
     */
    public void cacheResponse(String query, String response, List<Double> queryEmbedding) {
        String normalizedQuery = normalizeQuery(query);

        if (responseCache.size() >= MAX_CACHE_SIZE) {
            evictLRUEntries(10);
        }

        responseCache.put(normalizedQuery,
                new CacheEntry(query, response, queryEmbedding));
        System.out.println("💾 Response cached: " + query
                + " | Cache size: " + responseCache.size());
    }

    /**
     * Get cache statistics for admin endpoint.
     */
    public Map<String, Object> getCacheStats() {
        long totalHits = responseCache.values().stream()
                .mapToLong(e -> e.hitCount).sum();
        long validEntries = responseCache.values().stream()
                .filter(e -> !isExpired(e)).count();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalCacheSize", responseCache.size());
        stats.put("validEntries", validEntries);
        stats.put("totalHits", totalHits);
        stats.put("similarityThreshold", SEMANTIC_SIMILARITY_THRESHOLD);
        stats.put("cacheSizePercentage",
                (double) responseCache.size() / MAX_CACHE_SIZE * 100);
        stats.put("ttlHours", CACHE_TTL_MS / (60 * 60 * 1000));
        return stats;
    }

    public void clearExpiredEntries() {
        int before = responseCache.size();
        responseCache.entrySet().removeIf(e -> isExpired(e.getValue()));
        System.out.println("🧹 Removed " + (before - responseCache.size())
                + " expired entries");
    }

    public void clearCache() {
        responseCache.clear();
        System.out.println("🗑️  Cache cleared");
    }

    // ==================== PRIVATE HELPERS ====================

    /**
     * Find a semantically similar cached question using cosine similarity
     * on the stored embeddings.
     *
     * This is the KEY METHOD — instead of comparing strings letter by letter,
     * we compare meaning vector by vector.
     */
    private Optional<CacheEntry> findSemanticallySimilar(List<Double> queryEmbedding) {
        return responseCache.values().stream()
                .filter(entry -> !isExpired(entry))
                .filter(entry -> entry.queryEmbedding != null
                        && !entry.queryEmbedding.isEmpty())
                .filter(entry -> {
                    double similarity = cosineSimilarity(queryEmbedding,
                            entry.queryEmbedding);
                    // Log similarity for debugging
                    if (similarity > 0.70) { // only log potentially close matches
                        System.out.println("   🔍 Semantic cache check: \""
                                + entry.query + "\" → similarity: "
                                + String.format("%.3f", similarity));
                    }
                    return similarity >= SEMANTIC_SIMILARITY_THRESHOLD;
                })
                .max(Comparator.comparingDouble(e ->
                        cosineSimilarity(queryEmbedding, e.queryEmbedding)));
    }

    /**
     * Cosine similarity between two vectors.
     * Same formula used in InMemoryVectorStore and RetrieverService.
     * Returns value between -1 and 1. Higher = more similar.
     */
    private double cosineSimilarity(List<Double> a, List<Double> b) {
        if (a == null || b == null || a.size() != b.size()) return 0.0;

        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.size(); i++) {
            dot   += a.get(i) * b.get(i);
            normA += a.get(i) * a.get(i);
            normB += b.get(i) * b.get(i);
        }
        if (normA == 0 || normB == 0) return 0.0;
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private String normalizeQuery(String query) {
        return query.trim()
                .toLowerCase()
                .replaceAll("\\s+", " ")
                .replaceAll("[?!.]$", "")
                .replaceAll("[^a-z0-9\\s]", "");
    }

    private boolean isExpired(CacheEntry entry) {
        return System.currentTimeMillis() - entry.timestamp > CACHE_TTL_MS;
    }

    private void evictLRUEntries(int count) {
        responseCache.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> e.getValue().timestamp))
                .limit(count)
                .forEach(e -> responseCache.remove(e.getKey()));
        System.out.println("⚠️  Evicted " + count + " LRU entries");
    }
}