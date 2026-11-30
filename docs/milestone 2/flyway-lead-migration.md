# Flyway Migration Notes — SKN-53 (`SCRUM-218` / `SCRUM-222`)

## `V52__create_lead_table.sql`

Creates the `lead` table supporting FR-39 (WhatsApp lead capture) and FR-40 (owner/agent leads inbox and status updates).

| Column | Type | Constraints | Notes |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Surrogate key |
| `property_id` | `BIGINT` | `NOT NULL REFERENCES property (id) ON DELETE CASCADE` | Target listing |
| `user_id` | `BIGINT` | `REFERENCES users (id) ON DELETE SET NULL` | Inquiring user (nullable if user deleted or anonymous) |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'NEW'`, `CHECK (status IN ('NEW', 'CONTACTED', 'CLOSED'))` | Lifecycle status |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Inquiry timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Last status update timestamp |

### Indexes
- `idx_lead_property_status_created` on `lead (property_id, status, created_at DESC)` — supports owner/agent inbox filtering and newest-first pagination.
