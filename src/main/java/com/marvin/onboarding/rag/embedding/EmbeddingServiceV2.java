package com.marvin.onboarding.rag.embedding;

import com.marvin.onboarding.config.EmbeddingProperties;
import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.model.ChunkEmbedding;
import com.marvin.onboarding.rag.model.TextChunk;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmbeddingServiceV2 {

    private final EmbeddingProperties embeddingProperties;
    private final EmbeddingModel embeddingModel;

    public List<ChunkEmbedding> generateEmbeddings(List<DocumentChunk> chunks) {

        int batchSize = embeddingProperties.getBatchSize();
        List<ChunkEmbedding> result = new ArrayList<>();

        for (int i = 0; i < chunks.size(); i += batchSize) {
            List<DocumentChunk> batch =
                    chunks.subList(i, Math.min(i + batchSize, chunks.size()));

            List<TextSegment> segments = batch.stream()
                    .map(chunk -> {
                        // Strip image coordinate markers completely in-memory to ensure zero vector embedding noise
                        String textToEmbed = chunk.getChunkText().replaceAll("\\[IMG_LOC_ID:[a-fA-F0-9\\-]{36}\\]", "");
                        // Collapse redundant spaces and format nicely
                        textToEmbed = textToEmbed.replaceAll("\\s+", " ").trim();
                        return TextSegment.from(textToEmbed);
                    })
                    .toList();

            List<Embedding> embeddings =
                    embeddingModel.embedAll(segments).content();

            for (int j = 0; j < batch.size(); j++) {
                DocumentChunk chunk = batch.get(j);
                float[] vector = embeddings.get(j).vector();
                result.add(new ChunkEmbedding(
                        UUID.randomUUID(),
                        chunk.getId(),
                        chunk.getDocumentId(),
                        vector,
                        1 // dummy score now : // TODO: find a way to fix it.
                ));
                log.debug("Generated embedding for chunk {} with dimension: {}", chunk.getId(), vector.length);
            }
            log.info("Embedded batch {} to {}", i, i + batch.size());
        }
        return result;
    }
}
