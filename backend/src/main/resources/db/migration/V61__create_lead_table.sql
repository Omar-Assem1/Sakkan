CREATE TABLE IF NOT EXISTS lead (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES property (id),
    interested_user_id BIGINT NULL REFERENCES users (id),
    channel VARCHAR(20) NOT NULL DEFAULT 'WHATSAPP',
    status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_lead_channel CHECK (channel IN ('WHATSAPP')),
    CONSTRAINT chk_lead_status CHECK (status IN ('NEW', 'CONTACTED', 'CLOSED'))
);

-- Upgrade development databases created before the contract field was named interested_user_id.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema() AND table_name = 'lead' AND column_name = 'visitor_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema() AND table_name = 'lead' AND column_name = 'interested_user_id'
    ) THEN
        ALTER TABLE lead RENAME COLUMN visitor_id TO interested_user_id;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_lead_property_created_at ON lead (property_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_lead_interested_user_created_at ON lead (interested_user_id, created_at DESC);
