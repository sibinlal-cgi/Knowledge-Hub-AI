package com.marvin.onboarding_backend.service;

import jakarta.annotation.PostConstruct;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class DocumentService {

    @Value("${marvin.docs.path}")
    private String docsPath; // e.g., src/main/resources/docs

    private final List<String> passages = new ArrayList<>();
    private final StringBuilder extractedText = new StringBuilder();

    @PostConstruct
    public void init() {
        try {
            Path root = Paths.get(docsPath);
            if (!Files.exists(root)) {
                System.err.println("DocumentService: docs path does not exist: " + root.toAbsolutePath());
                return;
            }

            try (Stream<Path> walk = Files.walk(root)) {
                walk.filter(Files::isRegularFile).forEach(file -> {
                    try {
                        String filename = file.getFileName().toString();
                        try (InputStream is = Files.newInputStream(file)) {
                            String content = extractTextFromStream(is, filename);
                            if (content != null && !content.isBlank()) {
                                extractedText.append("\n\n").append(content);
                                addPassages(content);
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("DocumentService: failed to read " + file + " -> " + e.getMessage());
                    }
                });
            }

            System.out.println("DocumentService loaded passages: " + passages.size());
        } catch (Exception ex) {
            System.err.println("DocumentService init error: " + ex.getMessage());
        }
    }

    private void addPassages(String content) {
        String[] paras = content.split("\\r?\\n\\s*\\r?\\n");
        for (String p : paras) {
            String trimmed = p.trim();
            if (!trimmed.isBlank()) {
                int chunkSize = 500;
                for (int i = 0; i < trimmed.length(); i += chunkSize) {
                    int end = Math.min(trimmed.length(), i + chunkSize);
                    passages.add(trimmed.substring(i, end));
                }
            }
        }
    }

    private String extractTextFromStream(InputStream inputStream, String filename) throws Exception {
        String lower = filename.toLowerCase();

        if (lower.endsWith(".pdf")) {
            try (PDDocument document = PDDocument.load(inputStream)) {
                return new PDFTextStripper().getText(document);
            }
        } else if (lower.endsWith(".doc") || lower.endsWith(".docx")) {
            try (XWPFDocument doc = new XWPFDocument(inputStream)) {
                return new XWPFWordExtractor(doc).getText();
            }
        } else if (lower.endsWith(".txt")) {
            byte[] all = inputStream.readAllBytes();
            return new String(all, StandardCharsets.UTF_8);
        } else {
            return "";
        }
    }

    public String getExtractedText() {
        return extractedText.toString();
    }

    public String getTopKRelevant(String query, int k) {
        if (query == null || query.isBlank() || passages.isEmpty()) {
            return "";
        }

        String[] tokens = query.toLowerCase().split("\\W+");
        Set<String> tokenSet = Arrays.stream(tokens)
                .filter(s -> s.length() > 1)
                .collect(Collectors.toSet());

        List<ScoredPassage> scored = new ArrayList<>();
        for (String p : passages) {
            String low = p.toLowerCase();
            int score = 0;
            for (String t : tokenSet) {
                if (low.contains(t)) {
                    score++;
                }
            }
            if (score > 0) {
                scored.add(new ScoredPassage(p, score));
            }
        }

        if (scored.isEmpty()) {
            return passages.stream()
                    .limit(Math.max(1, k))
                    .collect(Collectors.joining("\n\n"));
        }

        List<String> top = scored.stream()
                .sorted(Comparator.comparingInt(ScoredPassage::getScore).reversed()
                        .thenComparingInt(sp -> sp.getText().length()))
                .limit(k)
                .map(ScoredPassage::getText)
                .collect(Collectors.toList());

        return String.join("\n\n", top);
    }

    private static class ScoredPassage {
        private final String text;
        private final int score;

        ScoredPassage(String t, int s) {
            text = t;
            score = s;
        }

        public String getText() {
            return text;
        }

        public int getScore() {
            return score;
        }
    }
}