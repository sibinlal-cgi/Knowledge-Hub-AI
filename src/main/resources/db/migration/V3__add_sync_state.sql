-- Flyway Migration: V3__add_sync_state.sql
-- Description: Creates table to store delta token and synchronization state for document connectors.

CREATE TABLE sync_state (
    connector_type VARCHAR(50) PRIMARY KEY,
    delta_token TEXT,
    last_sync_at TIMESTAMP NOT NULL DEFAULT NOW()
);
