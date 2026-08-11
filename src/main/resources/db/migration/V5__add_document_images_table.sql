-- Migration: Add document_images table to track original document visual elements
CREATE TABLE document_images (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL,
    document_name VARCHAR(255) NOT NULL,
    version INTEGER NOT NULL,
    page_number INTEGER NOT NULL,
    image_index INTEGER NOT NULL,
    storage_path VARCHAR(512) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    width INTEGER,
    height INTEGER,
    checksum VARCHAR(64) NOT NULL,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

-- Optimize queries linking retrieved text chunks to page-level images
CREATE INDEX idx_doc_img_doc_page ON document_images (document_id, version, page_number);
CREATE INDEX idx_doc_img_document_version ON document_images (document_id, version);
CREATE INDEX idx_doc_img_checksum ON document_images (checksum);
