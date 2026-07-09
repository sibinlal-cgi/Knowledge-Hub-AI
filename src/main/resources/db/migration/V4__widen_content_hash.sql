-- Flyway Migration: V4__widen_content_hash.sql
-- Description: Alters the column content_hash in vector_documents to support 64-character SHA-256 hashes cleanly.

ALTER TABLE vector_documents ALTER COLUMN content_hash TYPE VARCHAR(64);
