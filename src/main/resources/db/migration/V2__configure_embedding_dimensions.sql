-- Flyway Migration: V2__configure_embedding_dimensions.sql
-- Description: Migrates pgvector embedding dimension from 3072 to 1536.
-- Safely truncates existing invalid data to ensure alter column type succeeds.

-- Safely clear existing incompatible 3072-dimensional embeddings
TRUNCATE TABLE chunk_embeddings CASCADE;

-- 1. Drop the existing HNSW index
DROP INDEX IF EXISTS idx_chunk_embeddings_vector;

-- 2. Alter embedding column from halfvec(3072) to halfvec(1536)
ALTER TABLE chunk_embeddings ALTER COLUMN embedding TYPE halfvec(1536);

-- 3. Recreate the HNSW index
CREATE INDEX idx_chunk_embeddings_vector
    ON chunk_embeddings
        USING hnsw (embedding halfvec_cosine_ops);
