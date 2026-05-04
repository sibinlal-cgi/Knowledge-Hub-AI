package com.marvin.onboarding_backend.rag.model;

import java.util.List;

public class VectorDocument {

    private String text;
    private String source;
    private List<Double> embedding;

    public VectorDocument(String text, String source, List<Double> embedding) {
        this.text = text;
        this.source = source;
        this.embedding = embedding;
    }

    public String getText() {
        return text;
    }

    public String getSource() {
        return source;
    }

    public List<Double> getEmbedding() {
        return embedding;
    }

    @Override
    public String toString() {
        return "VectorDocument{" +
                "source='" + source + '\'' +
                '}';
    }
}