package com.marvin.onboarding_backend.rag.ingestion;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ChunkingService {

    public List<String> chunkDocument(String text) {

        int maxSize = 800;
        int overlap = 150;

        List<String> chunks = new ArrayList<>();

        String[] paragraphs = text.split("\n\n");

        StringBuilder current = new StringBuilder();

        for (String p : paragraphs) {

            if (current.length() + p.length() < maxSize) {
                current.append(p).append("\n\n");
            } else {

                chunks.add(current.toString());

                int start = Math.max(0, current.length() - overlap);
                current = new StringBuilder(current.substring(start));

                current.append(p).append("\n\n");
            }
        }

        if (!current.isEmpty()) {
            chunks.add(current.toString());
        }

        return chunks;
    }
}