package com.marvin.onboarding_backend.service;

import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for caching chatbot responses to reduce API calls and improve response time.
 * Uses similarity-based matching to find cached responses for similar queries.
 */
@Service
public class ResponseCacheService {

    // Cache entry structure
    private static class CacheEntry {
        String query;
        String response;
        String context;
        long timestamp;
        int hitCount;
        
        CacheEntry(String query, String response, String context) {
            this.query = query;
            this.response = response;
            this.context = context;
            this.timestamp = System.currentTimeMillis();
            this.hitCount = 0;
        }
    }

    private final Map<String, CacheEntry> responseCache = new ConcurrentHashMap<>();
    
    // Configuration
    private final long CACHE_TTL_MILLISECONDS = 24 * 60 * 60 * 1000; // 24 hours
    private final int MAX_CACHE_SIZE = 1000;
    private final double SIMILARITY_THRESHOLD = 0.75; // 75% similarity threshold
    
    /**
     * Get cached response if available and similar enough
     */
    public String getCachedResponse(String query) {
        String normalizedQuery = normalizeQuery(query);
        
        // First try exact match
        CacheEntry directMatch = responseCache.get(normalizedQuery);
        if (directMatch != null && !isExpired(directMatch)) {
            directMatch.hitCount++;
            System.out.println("✅ Cache HIT (exact): " + query + " | Hit count: " + directMatch.hitCount);
            return directMatch.response;
        }
        
        // Then try similarity match
        Optional<CacheEntry> similarMatch = findSimilarCachedQuery(normalizedQuery);
        if (similarMatch.isPresent()) {
            CacheEntry entry = similarMatch.get();
            if (!isExpired(entry)) {
                entry.hitCount++;
                System.out.println("✅ Cache HIT (similar): " + query + " | Similar to: " + entry.query + " | Hit count: " + entry.hitCount);
                return entry.response;
            }
        }
        
        return null; // Cache miss
    }
    
    /**
     * Store response in cache
     */
    public void cacheResponse(String query, String response, String context) {
        String normalizedQuery = normalizeQuery(query);
        
        // Evict old entries if cache is full
        if (responseCache.size() >= MAX_CACHE_SIZE) {
            evictLRUEntries(10); // Remove 10 least recently used entries
        }
        
        responseCache.put(normalizedQuery, new CacheEntry(query, response, context));
        System.out.println("💾 Response cached: " + query + " | Cache size: " + responseCache.size());
    }
    
    /**
     * Get cache statistics
     */
    public Map<String, Object> getCacheStats() {
        long hitCount = responseCache.values().stream()
            .mapToLong(e -> e.hitCount)
            .sum();
        
        long validEntries = responseCache.values().stream()
            .filter(e -> !isExpired(e))
            .count();
        
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalCacheSize", responseCache.size());
        stats.put("validEntries", validEntries);
        stats.put("totalHits", hitCount);
        stats.put("cacheSizePercentage", (double) responseCache.size() / MAX_CACHE_SIZE * 100);
        stats.put("ttlHours", CACHE_TTL_MILLISECONDS / (60 * 60 * 1000));
        
        return stats;
    }
    
    /**
     * Clear expired entries from cache
     */
    public void clearExpiredEntries() {
        int initialSize = responseCache.size();
        responseCache.entrySet().removeIf(entry -> isExpired(entry.getValue()));
        int finalSize = responseCache.size();
        System.out.println("🧹 Cache cleanup: Removed " + (initialSize - finalSize) + " expired entries");
    }
    
    /**
     * Clear entire cache
     */
    public void clearCache() {
        responseCache.clear();
        System.out.println("🗑️  Cache cleared completely");
    }
    
    // ==================== PRIVATE HELPER METHODS ====================
    
    /**
     * Normalize query for consistent matching
     */
    private String normalizeQuery(String query) {
        return query.trim()
                .toLowerCase()
                .replaceAll("\\s+", " ")           // Multiple spaces to single
                .replaceAll("[?!.]$", "")          // Remove trailing punctuation
                .replaceAll("[^a-z0-9\\s]", "");   // Remove special characters
    }
    
    /**
     * Check if cache entry is expired
     */
    private boolean isExpired(CacheEntry entry) {
        return System.currentTimeMillis() - entry.timestamp > CACHE_TTL_MILLISECONDS;
    }
    
    /**
     * Find similar cached query using Jaro-Winkler similarity
     */
    private Optional<CacheEntry> findSimilarCachedQuery(String query) {
        return responseCache.values().stream()
            .filter(entry -> !isExpired(entry))
            .filter(entry -> calculateSimilarity(query, normalizeQuery(entry.query)) >= SIMILARITY_THRESHOLD)
            .max(Comparator.comparingDouble(e -> calculateSimilarity(query, normalizeQuery(e.query))));
    }
    
    /**
     * Calculate string similarity using Jaro-Winkler algorithm
     */
    private double calculateSimilarity(String str1, String str2) {
        if (str1.equals(str2)) return 1.0;
        if (str1.isEmpty() || str2.isEmpty()) return 0.0;
        
        int matches = 0;
        int transpositions = 0;
        int range = Math.max(str1.length(), str2.length()) / 2 - 1;
        if (range < 0) range = 0;
        
        boolean[] str1Matched = new boolean[str1.length()];
        boolean[] str2Matched = new boolean[str2.length()];
        
        // Find matches
        for (int i = 0; i < str1.length(); i++) {
            int start = Math.max(0, i - range);
            int end = Math.min(i + range + 1, str2.length());
            
            for (int j = start; j < end; j++) {
                if (str2Matched[j] || str1.charAt(i) != str2.charAt(j)) continue;
                str1Matched[i] = true;
                str2Matched[j] = true;
                matches++;
                break;
            }
        }
        
        if (matches == 0) return 0.0;
        
        // Find transpositions
        int k = 0;
        for (int i = 0; i < str1.length(); i++) {
            if (!str1Matched[i]) continue;
            while (!str2Matched[k]) k++;
            if (str1.charAt(i) != str2.charAt(k)) transpositions++;
            k++;
        }
        
        double jaroSimilarity = (matches / (double) str1.length() +
                                matches / (double) str2.length() +
                                (matches - transpositions / 2.0) / matches) / 3.0;
        
        // Winkler modification
        int commonPrefix = 0;
        for (int i = 0; i < Math.min(str1.length(), str2.length()) && commonPrefix < 4; i++) {
            if (str1.charAt(i) == str2.charAt(i)) {
                commonPrefix++;
            } else {
                break;
            }
        }
        
        return jaroSimilarity + (commonPrefix * 0.1 * (1 - jaroSimilarity));
    }
    
    /**
     * Evict least recently used entries
     */
    private void evictLRUEntries(int count) {
        responseCache.entrySet().stream()
            .sorted(Comparator.comparingLong(e -> e.getValue().timestamp))
            .limit(count)
            .forEach(e -> responseCache.remove(e.getKey()));
        System.out.println("⚠️  Evicted " + count + " LRU entries to manage cache size");
    }
}

