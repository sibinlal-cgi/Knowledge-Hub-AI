package com.marvin.onboarding_backend.rag.vectorstore;

import com.marvin.onboarding_backend.rag.model.VectorDocument;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * In-memory vector store for fast cosine similarity search.
 * Populated at startup from PostgreSQL (no re-embedding needed).
 *
 * NOTE: Cosine similarity is defined ONLY here.
 *       RetrieverService delegates to this class instead of re-implementing it.
 */
@Component
public class InMemoryVectorStore {

    private final List<VectorDocument> documents = new ArrayList<>();

    public void add(VectorDocument doc) {
        documents.add(doc);
    }

    public void clear() {
        documents.clear();
    }

    public int getDocumentCount() {
        return documents.size();
    }

    public List<VectorDocument> getAllDocuments() {
        return new ArrayList<>(documents);
    }

    /**
     * Search for the top-K most similar documents to the query embedding.
     */
    public List<VectorDocument> search(List<Double> queryEmbedding, int topK) {
        return documents.stream()
                .sorted(Comparator.comparingDouble(
                        (VectorDocument d) -> cosineSimilarity(queryEmbedding, d.getEmbedding())
                ).reversed())
                .limit(topK)
                .toList();
    }

    /**
     * Get similarity score between query and a specific document.
     * Used by RetrieverService for ranking/filtering.
     */
    public double getSimilarity(List<Double> queryEmbedding, VectorDocument doc) {
        return cosineSimilarity(queryEmbedding, doc.getEmbedding());
    }

    // ==================== SINGLE SOURCE OF TRUTH FOR COSINE SIMILARITY ====================

    private double cosineSimilarity(List<Double> a, List<Double> b) {
        if (a == null || b == null || a.size() != b.size()) return 0.0;

        double dot = 0, normA = 0, normB = 0;

        for (int i = 0; i < a.size(); i++) {
            double ai = a.get(i);
            double bi = b.get(i);
            dot   += ai * bi;
            normA += ai * ai;
            normB += bi * bi;
        }

        if (normA == 0 || normB == 0) return 0.0;
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}