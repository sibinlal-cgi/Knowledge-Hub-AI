package com.marvin.onboarding.repository;

import com.marvin.onboarding.model.ChunkEmbedding;
import com.marvin.onboarding.util.VectorUtility;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class VectorEmbeddingsRepository {

    private final JdbcTemplate jdbcTemplate;

    public void batchSave(List<ChunkEmbedding> embeddings,
                          String model,
                          String provider) {

        jdbcTemplate.batchUpdate("""
                INSERT INTO chunk_embeddings
                (id, chunk_id, embedding, embedding_model, embedding_provider)
                VALUES (?, ?, ?::halfvec, ?, ?)
                """,
                embeddings,
                embeddings.size(),
                (ps, embedding) -> {

                    String vector = VectorUtility.toPgVectorString(embedding.embedding());

                    ps.setObject(1, embedding.id());
                    ps.setObject(2, embedding.chunkId());
                    ps.setString(3, vector);
                    ps.setString(4, model);
                    ps.setString(5, provider);
                });
    }

}
