package com.marvin.onboarding_backend.rag.retrieval;

import com.marvin.onboarding_backend.rag.embedding.EmbeddingService;
import com.marvin.onboarding_backend.rag.model.VectorDocument;
import com.marvin.onboarding_backend.rag.vectorstore.InMemoryVectorStore;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class RetrieverService {

    private final EmbeddingService embeddingService;
    private final InMemoryVectorStore vectorStore;

    // similarity threshold (important!)
    private static final double SIMILARITY_THRESHOLD = 0.20;

    public RetrieverService(
            EmbeddingService embeddingService,
            InMemoryVectorStore vectorStore) {

        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
    }

    public String retrieve(String query, int k) throws Exception {

        List<Double> queryEmbedding = embeddingService.embed(query);

        List<VectorDocument> semanticResults =
                vectorStore.search(queryEmbedding, 15);

        List<VectorDocument> ranked =
                hybridRank(query, semanticResults)
                        .stream()
                        .limit(k)
                        .collect(Collectors.toList());

        if (ranked.isEmpty()) {
            return "";
        }

        StringBuilder context = new StringBuilder();

        for (VectorDocument doc : ranked) {

            context.append("[Source: ")
                    .append(doc.getSource())
                    .append("]\n")
                    .append(doc.getText())
                    .append("\n\n");
        }

        return context.toString();
    }

    private List<VectorDocument> hybridRank(String query, List<VectorDocument> docs) {

        return docs.stream()
                .map(doc -> new AbstractMap.SimpleEntry<>(
                        doc,
                        hybridScore(query, doc.getText())
                ))
                .filter(e -> e.getValue() >= SIMILARITY_THRESHOLD)
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    private double hybridScore(String query, String text) {

        double keywordScore = 0;

        String lowerText = text.toLowerCase();
        String[] words = query.toLowerCase().split("\\s+");

        for (String w : words) {

            if (w.length() < 3) continue;

            if (lowerText.contains(w))
                keywordScore += 1;
        }

        return keywordScore;
    }
}