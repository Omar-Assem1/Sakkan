-- SCRUM-166 (SKN-44): monthly rental payment schedule table (FR-32, FR-33, FR-34).
CREATE TABLE IF NOT EXISTS payment (
    id           BIGSERIAL PRIMARY KEY,
    contract_id  BIGINT                   NOT NULL,
    period_start DATE                     NOT NULL,
    period_end   DATE                     NOT NULL,
    due_date     DATE                     NOT NULL,
    amount       NUMERIC(14, 2)           NOT NULL,
    currency     VARCHAR(3)               NOT NULL,
    status       VARCHAR(20)              NOT NULL DEFAULT 'PENDING',
    paid_at      TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_payment_contract FOREIGN KEY (contract_id) REFERENCES contract (id),
    CONSTRAINT uq_payment_contract_period_start UNIQUE (contract_id, period_start),
    CONSTRAINT chk_payment_period_range CHECK (period_end >= period_start),
    CONSTRAINT chk_payment_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_payment_currency CHECK (currency IN ('EGP', 'USD')),
    CONSTRAINT chk_payment_status CHECK (status IN ('PENDING', 'PAID', 'OVERDUE')),
    CONSTRAINT chk_payment_paid_at_consistency CHECK ((status = 'PAID') = (paid_at IS NOT NULL))
);

-- Supports the idempotent overdue scheduled job (SCRUM-171: status = 'PENDING' AND due_date < today).
CREATE INDEX IF NOT EXISTS idx_payment_status_due_date
    ON payment (status, due_date);

-- Supports contract schedule lookups and payment history filtering by contract (SCRUM-172).
CREATE INDEX IF NOT EXISTS idx_payment_contract_id
    ON payment (contract_id);
