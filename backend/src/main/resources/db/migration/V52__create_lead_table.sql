-- SCRUM-218 (SKN-53): WhatsApp leads table for owner/agent leads inbox and status tracking (FR-39, FR-40).
CREATE TABLE IF NOT EXISTS lead (
    id          BIGSERIAL PRIMARY KEY,
    property_id BIGINT                   NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    user_id     BIGINT                   REFERENCES users (id) ON DELETE SET NULL,
    status      VARCHAR(20)              NOT NULL DEFAULT 'NEW',
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_lead_status CHECK (status IN ('NEW', 'CONTACTED', 'CLOSED'))
);

-- Supports owner/agent leads inbox queries filtered by property and status, ordered newest first.
CREATE INDEX IF NOT EXISTS idx_lead_property_status_created
    ON lead (property_id, status, created_at DESC);
