package com.marvin.onboarding_backend.rag.retrieval;

import com.marvin.onboarding_backend.rag.embedding.EmbeddingService;
import com.marvin.onboarding_backend.rag.model.VectorDocument;
import com.marvin.onboarding_backend.rag.vectorstore.InMemoryVectorStore;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Retrieves the most relevant document chunks for a given query.
 *
 * FIX: Cosine similarity is no longer duplicated here.
 *      We delegate to InMemoryVectorStore.getSimilarity() instead.
 */
@Service
public class RetrieverService {

    private final EmbeddingService embeddingService;
    private final InMemoryVectorStore vectorStore;

    private static final double SIMILARITY_THRESHOLD = 0.25;

    public RetrieverService(EmbeddingService embeddingService,
                            InMemoryVectorStore vectorStore) {
        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
    }

    public String retrieve(String query, int k) throws Exception {

        System.out.println("\n🔍 RETRIEVAL: \"" + query + "\"");

        int docCount = vectorStore.getDocumentCount();
        System.out.println("📊 Vector store: " + docCount + " documents");

        if (docCount == 0) {
            System.out.println("❌ Vector store is empty!");
            return "";
        }

        // Embed the query
        List<Double> queryEmbedding = embeddingService.embed(query);
        System.out.println("✓ Query embedded: " + queryEmbedding.size() + " dims");

        // Get top-50 candidates from vector store
        List<VectorDocument> candidates = vectorStore.search(queryEmbedding, 50);
        System.out.println("✓ Candidates: " + candidates.size());

        if (candidates.isEmpty()) return "";

        // Rank by similarity score — delegate to InMemoryVectorStore (single source of truth)
        List<AbstractMap.SimpleEntry<VectorDocument, Double>> ranked = candidates.stream()
                .map(doc -> {
                    double sim = vectorStore.getSimilarity(queryEmbedding, doc);
                    return new AbstractMap.SimpleEntry<>(doc, sim);
                })
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .toList();

        // Filter by threshold, then limit to k
        List<VectorDocument> filtered = ranked.stream()
                .filter(e -> e.getValue() >= SIMILARITY_THRESHOLD)
                .limit(k)
                .map(AbstractMap.SimpleEntry::getKey)
                .toList();

        // Fallback: if nothing passes the threshold, take top-k anyway
        if (filtered.isEmpty()) {
            System.out.println("⚠️  No docs met threshold " + SIMILARITY_THRESHOLD
                    + ", using top " + k + " results as fallback");
            filtered = ranked.stream()
                    .limit(k)
                    .map(AbstractMap.SimpleEntry::getKey)
                    .toList();
        }

        System.out.println("✅ Returning " + filtered.size() + " relevant docs");

        // Build context string
        StringBuilder context = new StringBuilder();
        for (VectorDocument doc : filtered) {
            context.append("[Source: ").append(doc.getSource()).append("]\n")
                    .append(doc.getText()).append("\n\n");
        }

        return context.toString();
    }
}