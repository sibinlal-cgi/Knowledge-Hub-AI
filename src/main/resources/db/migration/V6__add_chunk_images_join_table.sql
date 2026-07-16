-- Migration: Add document_chunk_images join table to map chunks to images relationally
CREATE TABLE document_chunk_images (
    chunk_id UUID NOT NULL,
    image_id UUID NOT NULL,
    PRIMARY KEY (chunk_id, image_id)
);

-- Optimize bidirectional relations
CREATE INDEX idx_chunk_img_lookup ON document_chunk_images (chunk_id);
CREATE INDEX idx_img_chunk_lookup ON document_chunk_images (image_id);
