package com.marvin.onboarding.service.document;

import java.util.UUID;

/**
 * Result returned from DocumentIngestionOrchestrator.ingest().
 * Serialized to JSON by Spring and returned to the API caller.
 */
public class IngestionResult {

    public final String  status;
    public final UUID  documentId;
    public final String  documentName;
    public final Integer version;
    public final String  checksum;
    public final Integer totalChunks;
    public final Integer newEmbeddings;
    public final Integer reusedEmbeddings;
    public final String  message;

    public IngestionResult(String status, UUID documentId, String documentName,
                           Integer version, String checksum, Integer totalChunks,
                           Integer newEmbeddings, Integer reusedEmbeddings,
                           String message) {
        this.status           = status;
        this.documentId       = documentId;
        this.documentName     = documentName;
        this.version          = version;
        this.checksum         = checksum;
        this.totalChunks      = totalChunks;
        this.newEmbeddings    = newEmbeddings;
        this.reusedEmbeddings = reusedEmbeddings;
        this.message          = message;
    }

    public static IngestionResult success(UUID documentId, String documentName,
                                          int version, String checksum,
                                          int chunks, int newEmb, int reused) {
        return new IngestionResult(
                "SUCCESS", documentId, documentName, version,
                checksum, chunks, newEmb, reused,
                "Document ingested successfully");
    }

    public static IngestionResult duplicate(UUID documentId, String documentName,
                                            int version, String checksum) {
        return new IngestionResult(
                "DUPLICATE", documentId, documentName, version,
                checksum, 0, 0, 0,
                "Document with identical content already exists. No re-ingestion needed.");
    }
}