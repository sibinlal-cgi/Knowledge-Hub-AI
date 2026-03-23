package com.marvin.onboarding_backend.rag.retrieval;

import com.marvin.onboarding_backend.rag.embedding.EmbeddingService;
import com.marvin.onboarding_backend.rag.model.VectorDocument;
import com.marvin.onboarding_backend.rag.vectorstore.InMemoryVectorStore;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class RetrieverService {

    private final EmbeddingService embeddingService;
    private final InMemoryVectorStore vectorStore;

    // similarity threshold (important!) - significantly lowered for better recall
    private static final double SIMILARITY_THRESHOLD = 0.25;

    public RetrieverService(
            EmbeddingService embeddingService,
            InMemoryVectorStore vectorStore) {

        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
    }

    public String retrieve(String query, int k) throws Exception {

        System.out.println("\n🔍 RETRIEVAL START: \"" + query + "\"");
        
        // Check if vector store has any documents
        int docCount = vectorStore.getDocumentCount();
        System.out.println("📊 Vector store contains: " + docCount + " documents");
        
        if (docCount == 0) {
            System.out.println("❌ CRITICAL: Vector store is EMPTY! Documents were not loaded.");
            return "";
        }

        List<Double> queryEmbedding;
        try {
            queryEmbedding = embeddingService.embed(query);
            System.out.println("✓ Query embedding generated: " + queryEmbedding.size() + " dimensions");
        } catch (Exception e) {
            System.out.println("❌ EMBEDDING FAILED: " + e.getMessage());
            throw new Exception("Embedding service failed: " + e.getMessage(), e);
        }
        System.out.println("✓ Query embedding generated: " + queryEmbedding.size() + " dimensions");

        // Get more results to filter through
        List<VectorDocument> semanticResults =
                vectorStore.search(queryEmbedding, 50);
        
        System.out.println("✓ Initial semantic search returned: " + semanticResults.size() + " documents");

        if (semanticResults.isEmpty()) {
            System.out.println("❌ No documents returned from vector store search");
            return "";
        }

        // Score and rank based on semantic similarity
        List<AbstractMap.SimpleEntry<VectorDocument, Double>> ranked = semanticResults.stream()
                        .map(doc -> {
                            double similarity = cosineSimilarity(queryEmbedding, doc.getEmbedding());
                            System.out.println("  - [" + doc.getSource() + "] similarity: " + String.format("%.4f", similarity));
                            return new AbstractMap.SimpleEntry<>(doc, similarity);
                        })
                        .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                        .toList();

        System.out.println("📈 Top similarity scores calculated");

        // Try with threshold first - FILTER FIRST, THEN LIMIT
        List<VectorDocument> filtered = ranked.stream()
                .filter(e -> e.getValue() >= SIMILARITY_THRESHOLD)
                .limit(k)
                .map(AbstractMap.SimpleEntry::getKey)  // ✅ Corrected to use getKey()
                .toList();

        System.out.println("🔽 After threshold filter: " + filtered.size() + " documents");

        // If no results with threshold, use top results anyway (fallback to best matches)
        if (filtered.isEmpty() && !ranked.isEmpty()) {
            System.out.println("⚠️  No documents met threshold " + SIMILARITY_THRESHOLD + ", using top " + k + " results anyway");
            filtered = ranked.stream()
                    .limit(k)
                    .map(AbstractMap.SimpleEntry::getKey)  // ✅ Corrected to use getKey()
                    .toList();
            System.out.println("✅ Fallback returned: " + filtered.size() + " documents");
        }

        if (filtered.isEmpty()) {
            System.out.println("❌ FINAL: No documents to return - filtered list is empty");
            return "";
        }

        System.out.println("✅ SUCCESS: Found " + filtered.size() + " relevant documents");
        
        StringBuilder context = new StringBuilder();

        for (VectorDocument doc : filtered) {

            context.append("[Source: ")
                    .append(doc.getSource())
                    .append("]\n")
                    .append(doc.getText())
                    .append("\n\n");
        }

        System.out.println("✓ Context compiled. Total length: " + context.length() + " characters");
        return context.toString();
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