package com.marvin.onboarding.service.document;

import java.io.IOException;
import java.util.UUID;

/**
 * Core interface decoupling the visual RAG ingestion pipeline from the physical storage medium.
 * Allows transparently swapping filesystem storage for S3, Azure Blob, or MinIO.
 */
public interface ImageStorageService {

    /**
     * Store raw image binary content.
     *
     * @param imageId the unique identifier to associate with the image
     * @param content raw bytes of the image
     * @param mimeType file format MIME type (e.g. image/png)
     * @return storage path identifier
     * @throws IOException if saving fails
     */
    String store(UUID imageId, byte[] content, String mimeType) throws IOException;

    /**
     * Retrieve stored image bytes.
     *
     * @param storagePath the stored file identifier or URI
     * @return raw image bytes
     * @throws IOException if retrieval fails
     */
    byte[] retrieve(String storagePath) throws IOException;

    /**
     * Delete stored image binary content.
     *
     * @param storagePath the stored file identifier or URI
     * @throws IOException if deletion fails
     */
    void delete(String storagePath) throws IOException;
}
