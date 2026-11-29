-- SCRUM-158 (SKN-43): rental contract table created from an accepted offer (FR-30, FR-31).
-- Table `payment` will be added in V51 (SCRUM-164).
-- TODO(SCRUM-136): consider adding a foreign key on offer_id once the offer module migration is merged.
CREATE TABLE IF NOT EXISTS contract (
    id           BIGSERIAL PRIMARY KEY,
    offer_id     BIGINT                   NOT NULL,
    property_id  BIGINT                   NOT NULL,
    owner_id     BIGINT                   NOT NULL,
    tenant_id    BIGINT                   NOT NULL,
    start_date   DATE                     NOT NULL,
    end_date     DATE                     NOT NULL,
    monthly_rent NUMERIC(14, 2)           NOT NULL,
    currency     VARCHAR(3)               NOT NULL,
    status       VARCHAR(20)              NOT NULL DEFAULT 'DRAFT',
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_contract_offer_id UNIQUE (offer_id),
    CONSTRAINT chk_contract_date_range CHECK (end_date > start_date),
    CONSTRAINT chk_contract_monthly_rent_positive CHECK (monthly_rent > 0),
    CONSTRAINT chk_contract_currency CHECK (currency IN ('EGP', 'USD')),
    CONSTRAINT chk_contract_status CHECK (status IN ('DRAFT', 'ACTIVE', 'COMPLETED', 'TERMINATED'))
);

-- Supports owner "My Contracts" queries.
CREATE INDEX IF NOT EXISTS idx_contract_owner_status
    ON contract (owner_id, status);

-- Supports tenant "My Contracts" and Maintenance's findActiveContract(tenantId, propertyId) lookup.
CREATE INDEX IF NOT EXISTS idx_contract_tenant_property_status
    ON contract (tenant_id, property_id, status);
