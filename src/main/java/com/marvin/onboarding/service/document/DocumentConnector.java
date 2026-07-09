package com.marvin.onboarding.service.document;

/**
 * Interface representing any external document provider (e.g., SharePoint, S3, Google Drive).
 * Implementations are responsible for fetching new/modified items, deleting removed items,
 * and managing their sync states.
 */
public interface DocumentConnector {
    String getSourceType();
    void synchronize();
}
