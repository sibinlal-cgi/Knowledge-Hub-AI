package com.marvin.onboarding.rag.embedding;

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

    private final EmbeddingModel embeddingModel;

    public List<ChunkEmbedding> generateEmbeddings(List<DocumentChunk> chunks) {

        int batchSize = 50;
        List<ChunkEmbedding> result = new ArrayList<>();

        for (int i = 0; i < chunks.size(); i += batchSize) {
            List<DocumentChunk> batch =
                    chunks.subList(i, Math.min(i + batchSize, chunks.size()));

            List<TextSegment> segments = batch.stream()
                    .map(chunk -> TextSegment.from(chunk.getChunkText()))
                    .toList();

            List<Embedding> embeddings =
                    embeddingModel.embedAll(segments).content();

            for (int j = 0; j < batch.size(); j++) {
                DocumentChunk chunk = batch.get(j);
                result.add(new ChunkEmbedding(
                        UUID.randomUUID(),
                        chunk.getId(),
                        chunk.getDocumentId(),
                        embeddings.get(j).vector(),
                        1 // dummy score now : // TODO: find a way to fix it.
                ));
                log.info("-----embeddings length---" + embeddings.get(j).vector().length);
            }
            log.info("Embedded batch {} to {}", i, i + batch.size());
        }
        return result;
    }
}
