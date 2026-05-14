package com.marvin.onboarding_backend.service.document;

/**
 * Thrown when document ingestion fails due to:
 * - Invalid file type or size
 * - Empty document
 * - Embedding failure
 *
 * Controller catches this and returns HTTP 400 Bad Request.
 */
public class IngestionException extends RuntimeException {

    public IngestionException(String message) {
        super(message);
    }

    public IngestionException(String message, Throwable cause) {
        super(message, cause);
    }
}