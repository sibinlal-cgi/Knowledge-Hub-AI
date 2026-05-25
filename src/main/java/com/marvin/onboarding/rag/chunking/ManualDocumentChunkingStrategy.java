package com.marvin.onboarding.rag.chunking;

import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.model.TextChunk;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ManualDocumentChunkingStrategy implements IChunkingStrategy {

    public List<TextChunk> getChunks(SourceDocument sourceDocument) {

        int maxSize = 800;
        int overlap = 150;

        List<TextChunk> textChunks = new ArrayList<>();
        List<String> chunks = new ArrayList<>();

        String[] paragraphs = sourceDocument.content().split("\n\n");

        StringBuilder current = new StringBuilder();
        int index = 0;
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
            textChunks.add(new TextChunk(UUID.randomUUID().toString(),
                    sourceDocument.documentId(), index++, current.toString(), sourceDocument.version()));
        }
        return textChunks;
    }

}
