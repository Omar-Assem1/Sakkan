CREATE TABLE IF NOT EXISTS maintenance_ticket (
    id                   BIGSERIAL PRIMARY KEY,
    property_id          BIGINT       NOT NULL REFERENCES property (id),
    -- No FK to contract(id): contract is created in V50, which executes after V35 on fresh databases.
    contract_id          BIGINT       NOT NULL,
    tenant_id            BIGINT       NOT NULL REFERENCES users (id),
    assigned_staff_id    BIGINT       NULL REFERENCES users (id),
    category             VARCHAR(32)  NOT NULL,
    priority             VARCHAR(16)  NOT NULL,
    status               VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
    title                VARCHAR(150) NOT NULL,
    description          TEXT         NOT NULL,
    preferred_visit_time VARCHAR(200) NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_maintenance_ticket_category CHECK (
        category IN ('PLUMBING', 'ELECTRICAL', 'HVAC', 'APPLIANCE', 'STRUCTURAL', 'PEST_CONTROL', 'GENERAL')
    ),
    CONSTRAINT chk_maintenance_ticket_priority CHECK (
        priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')
    ),
    CONSTRAINT chk_maintenance_ticket_status CHECK (
        status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED')
    )
);

CREATE INDEX IF NOT EXISTS idx_maintenance_ticket_tenant_id
    ON maintenance_ticket (tenant_id);

CREATE INDEX IF NOT EXISTS idx_maintenance_ticket_property_id
    ON maintenance_ticket (property_id);

CREATE INDEX IF NOT EXISTS idx_maintenance_ticket_contract_id
    ON maintenance_ticket (contract_id);

CREATE INDEX IF NOT EXISTS idx_maintenance_ticket_assigned_staff_id
    ON maintenance_ticket (assigned_staff_id);

CREATE INDEX IF NOT EXISTS idx_maintenance_ticket_status
    ON maintenance_ticket (status);
