-- SCRUM-136 / SCRUM-137 (SKN-39): offer persistence and one-active-offer invariant.
CREATE TABLE offer (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES property (id) ON DELETE RESTRICT,
    buyer_id BIGINT NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    amount NUMERIC(14, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    message VARCHAR(1000),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    expires_at TIMESTAMPTZ NOT NULL,
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_offer_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_offer_currency CHECK (currency IN ('EGP', 'USD')),
    CONSTRAINT chk_offer_status CHECK (status IN ('PENDING', 'COUNTERED', 'ACCEPTED', 'REJECTED', 'EXPIRED'))
);

-- COUNTERED remains active until it is accepted, rejected or expires.
CREATE UNIQUE INDEX uq_offer_active_buyer_property
    ON offer (buyer_id, property_id)
    WHERE archived = FALSE AND status IN ('PENDING', 'COUNTERED');

CREATE INDEX idx_offer_property_created_at ON offer (property_id, created_at DESC);
CREATE INDEX idx_offer_buyer_created_at ON offer (buyer_id, created_at DESC);
CREATE INDEX idx_offer_expirable
    ON offer (expires_at)
    WHERE archived = FALSE AND status IN ('PENDING', 'COUNTERED');
