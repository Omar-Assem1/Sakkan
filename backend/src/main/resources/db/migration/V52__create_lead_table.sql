CREATE TABLE IF NOT EXISTS lead (
    id          BIGSERIAL PRIMARY KEY,
    property_id BIGINT                   NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    user_id     BIGINT                   REFERENCES users (id) ON DELETE SET NULL,
    channel     VARCHAR(30)              NOT NULL DEFAULT 'WHATSAPP',
    status      VARCHAR(20)              NOT NULL DEFAULT 'NEW',
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_lead_status CHECK (status IN ('NEW', 'CONTACTED', 'CLOSED'))
);

CREATE INDEX IF NOT EXISTS idx_lead_property_status_created
    ON lead (property_id, status, created_at DESC);
