CREATE TABLE IF NOT EXISTS lead (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES property (id),
    visitor_id BIGINT NULL REFERENCES users (id),
    channel VARCHAR(20) NOT NULL DEFAULT 'WHATSAPP',
    status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_lead_channel CHECK (channel IN ('WHATSAPP')),
    CONSTRAINT chk_lead_status CHECK (status IN ('NEW', 'CONTACTED', 'CLOSED'))
);

CREATE INDEX IF NOT EXISTS idx_lead_property_created_at ON lead (property_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_lead_visitor_created_at ON lead (visitor_id, created_at DESC);
