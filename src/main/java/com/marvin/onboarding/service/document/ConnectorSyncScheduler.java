package com.marvin.onboarding.service.document;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.List;

/**
 * Periodically triggers synchronization on all registered Document Connectors.
 * <p>
 * Follows the Open/Closed Principle: if new connectors are added (e.g., S3Connector), 
 * they are automatically discovered and scheduled without modifying this class.
 */
@Configuration
//@EnableScheduling
@RequiredArgsConstructor
@Slf4j
public class ConnectorSyncScheduler {

    private final List<DocumentConnector> connectors;

    /**
     * Executes periodic synchronization. 
     * Default execution rate: every hour (3,600,000 milliseconds)
     * Default initial delay: 1 minute (60,000 milliseconds) after system boot
     */
    @Scheduled(
            fixedRateString = "${sharepoint.sync.rate-ms:259200000}",
            initialDelayString = "${sharepoint.sync.initial-delay-ms:60000}"
    )
    public void executeSynchronization() {
        log.info("ConnectorSyncScheduler - Triggering sync on {} registered connectors.", connectors.size());
        
        for (DocumentConnector connector : connectors) {
            try {
                log.info("ConnectorSyncScheduler - Starting synchronisation for connector: {}", connector.getSourceType());
                connector.synchronize();
            } catch (Exception e) {
                log.error("ConnectorSyncScheduler - Sync run failed for connector: {}", connector.getSourceType(), e);
            }
        }
        
        log.info("ConnectorSyncScheduler - Sync execution loop completed.");
    }
}
