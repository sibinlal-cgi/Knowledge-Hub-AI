package com.marvin.onboarding.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Persists the delta token and synchronization progress for various document connectors.
 */
@Entity
@Table(name = "sync_state")
public class SyncState {

    @Id
    @Column(name = "connector_type", length = 50, nullable = false)
    private String connectorType;

    @Column(name = "delta_token", columnDefinition = "TEXT")
    private String deltaToken;

    @Column(name = "last_sync_at", nullable = false)
    private LocalDateTime lastSyncAt;

    public SyncState() {}

    public SyncState(String connectorType, String deltaToken, LocalDateTime lastSyncAt) {
        this.connectorType = connectorType;
        this.deltaToken = deltaToken;
        this.lastSyncAt = lastSyncAt;
    }

    public String getConnectorType() {
        return connectorType;
    }

    public void setConnectorType(String connectorType) {
        this.connectorType = connectorType;
    }

    public String getDeltaToken() {
        return deltaToken;
    }

    public void setDeltaToken(String deltaToken) {
        this.deltaToken = deltaToken;
    }

    public LocalDateTime getLastSyncAt() {
        return lastSyncAt;
    }

    public void setLastSyncAt(LocalDateTime lastSyncAt) {
        this.lastSyncAt = lastSyncAt;
    }
}
