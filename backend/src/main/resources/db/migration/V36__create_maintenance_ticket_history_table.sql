CREATE TABLE IF NOT EXISTS maintenance_ticket_history (
    id                BIGSERIAL PRIMARY KEY,
    ticket_id         BIGINT       NOT NULL REFERENCES maintenance_ticket (id) ON DELETE CASCADE,
    previous_status   VARCHAR(16)  NULL,
    new_status        VARCHAR(16)  NOT NULL,
    assigned_staff_id BIGINT       NULL REFERENCES users (id),
    changed_by        VARCHAR(100) NOT NULL,
    occurred_at       TIMESTAMPTZ  NOT NULL,
    CONSTRAINT chk_maintenance_ticket_history_previous_status CHECK (
        previous_status IS NULL
        OR previous_status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED')
    ),
    CONSTRAINT chk_maintenance_ticket_history_new_status CHECK (
        new_status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED')
    )
);

-- Covers ordered history reads (ORDER BY occurred_at DESC, id DESC) for a given ticket without sorting.
CREATE INDEX IF NOT EXISTS idx_maintenance_ticket_history_ticket_occurred
    ON maintenance_ticket_history (ticket_id, occurred_at DESC, id DESC);
