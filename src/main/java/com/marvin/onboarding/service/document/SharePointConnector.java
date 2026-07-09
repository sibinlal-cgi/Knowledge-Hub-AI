package com.marvin.onboarding.service.document;

import com.microsoft.graph.models.DriveItem;
import com.microsoft.graph.models.odataerrors.MainError;
import com.microsoft.graph.models.odataerrors.ODataError;
import com.microsoft.graph.drives.item.items.item.delta.DeltaGetResponse;
import com.microsoft.graph.serviceclient.GraphServiceClient;
import com.marvin.onboarding.entity.SyncState;
import com.marvin.onboarding.model.IngestionRequest;
import com.marvin.onboarding.repository.SyncStateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Concrete implementation of DocumentConnector for SharePoint Online.
 * <p>
 * Synchronizes files from a target SharePoint Site using Microsoft Graph Delta Queries.
 * Saves the progress (full delta link) to the database to support incremental synchronization.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SharePointConnector implements DocumentConnector {

    private final GraphServiceClient graphClient;
    private final SyncStateRepository syncStateRepository;
    private final UnifiedIngestionPipeline ingestionPipeline;

    @Value("${sharepoint.site-url:dummy-site-url}")
    private String siteUrl;

    @Value("${sharepoint.enabled:false}")
    private boolean enabled;

    @Override
    public String getSourceType() {
        return "SHAREPOINT";
    }

    @Override
    public void synchronize() {
        if (!enabled) {
            log.info("SharePointConnector - Integration is disabled. Skipping synchronization.");
            return;
        }

        if ("dummy-site-url".equals(siteUrl) || siteUrl.isBlank()) {
            log.warn("SharePointConnector - SharePoint site URL is not configured. Skipping synchronization.");
            return;
        }

        String resolvedSiteId = resolveSiteId(siteUrl);
        log.info("SharePointConnector - Site identifier passed to Microsoft Graph: {}", resolvedSiteId);

        try {
            // 1. Resolve site's default drive ID
            log.info("SharePointConnector - Resolving default document library drive for site: {}", resolvedSiteId);
            var drive = graphClient.sites().bySiteId(resolvedSiteId).drive().get();
            if (drive == null || drive.getId() == null) {
                log.error("SharePointConnector - Failed to retrieve default drive for site ID: {}", resolvedSiteId);
                return;
            }
            String driveId = drive.getId();
            log.info("SharePointConnector - Resolved default drive ID: {}", driveId);

            // 2. Retrieve the existing sync state and delta link
            Optional<SyncState> stateOpt = syncStateRepository.findById(getSourceType());
            String deltaLink = stateOpt.map(SyncState::getDeltaToken).orElse(null);

            log.info("SharePointConnector - Retrieving delta items from SharePoint. Existing delta link present: {}", 
                    deltaLink != null);

            // 3. Fetch delta items from MS Graph
            DeltaGetResponse deltaResponse;
            try {
                if (deltaLink != null && !deltaLink.isBlank()) {
                    deltaResponse = graphClient.drives()
                            .byDriveId(driveId)
                            .items()
                            .byDriveItemId("root")
                            .delta()
                            .withUrl(deltaLink)
                            .get();
                } else {
                    deltaResponse = graphClient.drives()
                            .byDriveId(driveId)
                            .items()
                            .byDriveItemId("root")
                            .delta()
                            .get();
                }
            } catch (Exception ex) {
                log.error("SharePointConnector - Failed to retrieve delta from Microsoft Graph. Checking token validity.", ex);
                // In case of expired/invalid delta token/link, fallback to initial sync (null token)
                if (deltaLink != null) {
                    log.warn("SharePointConnector - Retrying synchronization with a clean session.");
                    deltaResponse = graphClient.drives()
                            .byDriveId(driveId)
                            .items()
                            .byDriveItemId("root")
                            .delta()
                            .get();
                } else {
                    throw ex;
                }
            }

            // 4. Process all paginated changes
            int processedCount = 0;
            int deletedCount = 0;
            String newDeltaLink = null;

            while (deltaResponse != null) {
                List<DriveItem> items = deltaResponse.getValue();
                if (items != null) {
                    for (DriveItem item : items) {
                        // Graph Delta Query returns folder structures and file updates
                        if (item.getFolder() != null) {
                            // Folders can be ignored for direct text extraction/chunking
                            continue;
                        }

                        String itemName = item.getName();
                        
                        // Check if item was removed/deleted in SharePoint (Kiota SDK getDeleted() replaces getRemoved())
                        if (item.getDeleted() != null) {
                            log.info("SharePointConnector - Item removed from SharePoint: {}", itemName);
                            ingestionPipeline.deleteDocument(itemName);
                            deletedCount++;
                        } else if (item.getFile() != null) {
                            log.info("SharePointConnector - Item added/modified in SharePoint: {}", itemName);
                            processDriveItem(driveId, item);
                            processedCount++;
                        }
                    }
                }

                // Retrieve next page or get the final delta link
                String nextLink = deltaResponse.getOdataNextLink();
                if (nextLink != null && !nextLink.isEmpty()) {
                    deltaResponse = graphClient.drives()
                            .byDriveId(driveId)
                            .items()
                            .byDriveItemId("root")
                            .delta()
                            .withUrl(nextLink)
                            .get();
                } else {
                    // Extract delta link safely
                    String finalLink = deltaResponse.getOdataDeltaLink();
                    if (finalLink == null) {
                        var additionalData = deltaResponse.getAdditionalData();
                        if (additionalData != null && additionalData.containsKey("@odata.deltaLink")) {
                            Object linkObj = additionalData.get("@odata.deltaLink");
                            if (linkObj != null) {
                                finalLink = linkObj.toString();
                            }
                        }
                    }
                    if (finalLink != null && !finalLink.isEmpty()) {
                        newDeltaLink = finalLink;
                    }
                    deltaResponse = null;
                }
            }

            // 5. Persist the new delta link for incremental sync
            if (newDeltaLink != null) {
                SyncState state = stateOpt.orElseGet(() -> {
                    SyncState s = new SyncState();
                    s.setConnectorType(getSourceType());
                    return s;
                });
                state.setDeltaToken(newDeltaLink);
                state.setLastSyncAt(LocalDateTime.now());
                syncStateRepository.save(state);
                log.info("SharePointConnector - Successfully persisted new delta link: {}", newDeltaLink);
            }

            log.info("SharePointConnector - Sync run completed. Processed: {} changes, Deleted: {} items.", 
                    processedCount, deletedCount);

        } catch (ODataError e) {
            log.error("SharePointConnector - Critical OData Error from Microsoft Graph. Response Status: {}", e.getResponseStatusCode());
            MainError mainError = e.getError();
            if (mainError != null) {
                log.error("SharePointConnector - Graph Error Code: {}", mainError.getCode());
                log.error("SharePointConnector - Graph Error Message: {}", mainError.getMessage());
                if (mainError.getInnerError() != null) {
                    log.error("SharePointConnector - Request ID: {}", mainError.getInnerError().getRequestId());
                    log.error("SharePointConnector - Error Date: {}", mainError.getInnerError().getDate());
                }
            } else {
                log.error("SharePointConnector - General OData Error Message: {}", e.getMessage());
            }
        } catch (Exception e) {
            log.error("SharePointConnector - Critical failure during SharePoint Online synchronization", e);
        }
    }

    /**
     * Downloads file content from SharePoint and routes it into the Unified Ingestion Pipeline.
     */
    private void processDriveItem(String driveId, DriveItem item) {
        String filename = item.getName();
        long size = item.getSize() != null ? item.getSize() : 0L;
        String itemId = item.getId();

        log.info("SharePointConnector - Downloading file: {} (Size: {} bytes)", filename, size);

        try {
            // Get content stream (Network call - done OUTSIDE DB transaction)
            InputStream fileStream = graphClient.drives()
                    .byDriveId(driveId)
                    .items()
                    .byDriveItemId(itemId)
                    .content()
                    .get();

            if (fileStream == null) {
                log.warn("SharePointConnector - Received null stream for item: {}", filename);
                return;
            }

            // Map additional SharePoint-specific fields to our extensible metadata
            Map<String, String> meta = new HashMap<>();
            meta.put("sharepoint_id", itemId);
            if (item.getWebUrl() != null) {
                meta.put("source_url", item.getWebUrl());
            }
            if (item.getLastModifiedBy() != null && item.getLastModifiedBy().getUser() != null) {
                meta.put("last_modified_by", item.getLastModifiedBy().getUser().getDisplayName());
            }

            IngestionRequest req = new IngestionRequest(
                    filename,
                    fileStream,
                    size,
                    getSourceType(),
                    meta
                );

            // Forward to source-agnostic pipeline
            ingestionPipeline.ingest(req);

        } catch (Exception e) {
            log.error("SharePointConnector - Failed to process and download SharePoint item: {}", filename, e);
        }
    }

    /**
     * Intelligently resolves the configured SharePoint Site identifier into a format 
     * expected by Microsoft Graph API (hostname:/sites/siteName).
     * <p>
     * Supports:
     * 1. Full SharePoint URLs: https://marv1n.sharepoint.com/sites/TestEngagement
     * 2. Relative site paths (backward compatible): marv1n.sharepoint.com:/sites/TestEngagement
     * 3. Composite site IDs (backward compatible): marv1n.sharepoint.com,siteCollectionId,siteId
     *
     * @param configuredSiteUrl the input site identifier/url from properties
     * @return a Graph-compatible site ID or path string
     */
    private String resolveSiteId(String configuredSiteUrl) {
        if (configuredSiteUrl == null || configuredSiteUrl.isBlank()) {
            return configuredSiteUrl;
        }

        String cleaned = configuredSiteUrl.trim();
        log.info("SharePointConnector - Configured Site URL: {}", cleaned);

        // If it starts with http:// or https://, we parse and format it dynamically
        if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) {
            try {
                java.net.URI uri = new java.net.URI(cleaned);
                String host = uri.getHost(); // e.g., "marv1n.sharepoint.com"
                String path = uri.getPath(); // e.g., "/sites/TestEngagement"

                // Extract "/sites/SiteName" relative path
                String sitePath = "/";
                if (path != null && path.contains("/sites/")) {
                    int startIndex = path.indexOf("/sites/");
                    int nextSlash = path.indexOf("/", startIndex + 7);
                    if (nextSlash != -1) {
                        sitePath = path.substring(startIndex, nextSlash);
                    } else {
                        sitePath = path.substring(startIndex);
                    }
                }

                // Path-based site IDs require a trailing colon (':') to close the path segment 
                // when chaining nested sub-resources (such as /drive) in Microsoft Graph SDK v6
                String resolved = host + ":" + sitePath + ":";
                log.info("SharePointConnector - Resolved Graph Site ID/path: {}", resolved);
                return resolved;
            } catch (Exception e) {
                log.warn("SharePointConnector - Failed to parse site URL: {}. Falling back to configured value.", cleaned, e);
            }
        }

        log.info("SharePointConnector - Using backward-compatible raw Site ID/path: {}", cleaned);
        return cleaned;
    }
}
