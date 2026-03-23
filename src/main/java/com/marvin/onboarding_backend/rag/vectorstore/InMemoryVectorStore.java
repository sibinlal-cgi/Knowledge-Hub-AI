package com.marvin.onboarding_backend.rag.vectorstore;

import com.marvin.onboarding_backend.rag.model.VectorDocument;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class InMemoryVectorStore {

    private final List<VectorDocument> documents = new ArrayList<>();

    public void add(VectorDocument doc) {
        documents.add(doc);
        System.out.println("📌 Added document chunk. Total documents in store: " + documents.size());
    }

    public int getDocumentCount() {
        return documents.size();
    }

    public List<VectorDocument> getAllDocuments() {
        return new ArrayList<>(documents);
    }

    public List<VectorDocument> search(List<Double> queryEmbedding, int topK) {

        return documents.stream()
                .sorted(Comparator.comparingDouble(
                        (VectorDocument d) -> cosineSimilarity(queryEmbedding, d.getEmbedding())
                ).reversed())
                .limit(topK)
                .toList();
    }

    private double cosineSimilarity(List<Double> a, List<Double> b) {

        if (a.size() != b.size()) return 0;

        double dot = 0;
        double normA = 0;
        double normB = 0;

        for (int i = 0; i < a.size(); i++) {

            dot += a.get(i) * b.get(i);
            normA += a.get(i) * a.get(i);
            normB += b.get(i) * b.get(i);
        }

        if (normA == 0 || normB == 0) return 0;

        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}

