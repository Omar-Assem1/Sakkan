# Flyway Migrations — Property Maintenance (`V35`–`V39`)

Database schema reference for the Milestone 2 Property Maintenance module (`SCRUM-185`, `SCRUM-190`, `SCRUM-195`).

---

## 1. Migration Inventory

| Version / Story | Script | Action | Summary |
|---|---|---|---|
| `V35` (`SCRUM-185`) | [`V35__create_maintenance_ticket_table.sql`](../../../backend/src/main/resources/db/migration/V35__create_maintenance_ticket_table.sql) | `CREATE TABLE` + 5 indexes | Creates `maintenance_ticket` with category/priority/status `CHECK` constraints and lookup indexes |
| — (`SCRUM-190`) | *None required* | Reuses `V35` | Lifecycle transitions update `status`, `assigned_staff_id`, and `updated_at` on `maintenance_ticket` under `SELECT ... FOR UPDATE` |
| `V36` (`SCRUM-195`) | [`V36__create_maintenance_ticket_history_table.sql`](../../../backend/src/main/resources/db/migration/V36__create_maintenance_ticket_history_table.sql) | `CREATE TABLE` + 1 composite index | Creates append-only `maintenance_ticket_history` with cascade delete and newest-first covering index |

---

## 2. `V35__create_maintenance_ticket_table.sql` (`SCRUM-185` / `SKN-47`)

Creates `maintenance_ticket` backing [`MaintenanceTicket.java`](../../../backend/src/main/java/com/sakan/maintenance/domain/MaintenanceTicket.java).

### Columns & Foreign Keys

| Column | PostgreSQL Type | Nullability & Default | Foreign Key / Notes |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Surrogate ticket identifier |
| `property_id` | `BIGINT` | `NOT NULL` | `REFERENCES property (id)` (`V1__baseline_schema.sql`) |
| `contract_id` | `BIGINT` | `NOT NULL` | Stores validated `ACTIVE` lease ID via `ActiveLeaseLookup`. Intentionally omits an SQL FK to `contract(id)` because `V50__create_contract_table.sql` runs after `V35` on clean databases |
| `tenant_id` | `BIGINT` | `NOT NULL` | `REFERENCES users (id)` — submitting `BUYER_TENANT` |
| `assigned_staff_id` | `BIGINT` | `NULL` | `REFERENCES users (id)` — populated when assigned to an enabled `MAINTENANCE_STAFF` user |
| `category` | `VARCHAR(32)` | `NOT NULL` | Constrained by `chk_maintenance_ticket_category` |
| `priority` | `VARCHAR(16)` | `NOT NULL` | Constrained by `chk_maintenance_ticket_priority` |
| `status` | `VARCHAR(16)` | `NOT NULL DEFAULT 'OPEN'` | Constrained by `chk_maintenance_ticket_status` |
| `title` | `VARCHAR(150)` | `NOT NULL` | Short issue summary (`@Size(max = 150)`) |
| `description` | `TEXT` | `NOT NULL` | Detailed issue description (`@Size(max = 2000)` at DTO boundary) |
| `preferred_visit_time` | `VARCHAR(200)` | `NULL` | Optional tenant visit window (`@Size(max = 200)`) |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Creation timestamp supplied via injected `Clock` |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Last lifecycle mutation timestamp |

### `CHECK` Constraints
- `chk_maintenance_ticket_category`: `category IN ('PLUMBING', 'ELECTRICAL', 'HVAC', 'APPLIANCE', 'STRUCTURAL', 'PEST_CONTROL', 'GENERAL')`
- `chk_maintenance_ticket_priority`: `priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')`
- `chk_maintenance_ticket_status`: `status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED')`

### Indexes
- `idx_maintenance_ticket_tenant_id` on `maintenance_ticket (tenant_id)` — tenant scoped listing and `existsByTenantIdAndPropertyId`.
- `idx_maintenance_ticket_property_id` on `maintenance_ticket (property_id)` — owner/agent managed-property `IN (...)` predicates and property modal filters.
- `idx_maintenance_ticket_contract_id` on `maintenance_ticket (contract_id)` — lease-level correlation.
- `idx_maintenance_ticket_assigned_staff_id` on `maintenance_ticket (assigned_staff_id)` — staff queue predicates and `existsByAssignedStaffIdAndPropertyId`.
- `idx_maintenance_ticket_status` on `maintenance_ticket (status)` — status filter queries.

---

## 3. Why `SCRUM-190` (`SKN-48`) Required No Flyway Migration

`SCRUM-190` introduced staff assignment, reassignment, work start, and resolution without schema changes:
1. `V35` already provisioned `assigned_staff_id`, `status` (with all 4 lifecycle values in `chk_maintenance_ticket_status`), and `updated_at`.
2. Concurrent assignment/status mutations are serialized at the database row level using `@Lock(LockModeType.PESSIMISTIC_WRITE)` on [`MaintenanceTicketRepository.findByIdForUpdate`](../../../backend/src/main/java/com/sakan/maintenance/repository/MaintenanceTicketRepository.java) (`SELECT ... FOR UPDATE`), avoiding any need for an optimistic `@Version` column migration.

---

## 4. `V36__create_maintenance_ticket_history_table.sql` (`SCRUM-195` / `SKN-49`)

Creates `maintenance_ticket_history` backing [`MaintenanceTicketHistory.java`](../../../backend/src/main/java/com/sakan/maintenance/domain/MaintenanceTicketHistory.java).

### Columns & Foreign Keys

| Column | PostgreSQL Type | Nullability | Foreign Key / Notes |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Tie-breaker for identical `occurred_at` timestamps |
| `ticket_id` | `BIGINT` | `NOT NULL` | `REFERENCES maintenance_ticket (id) ON DELETE CASCADE` |
| `previous_status` | `VARCHAR(16)` | `NULL` | `NULL` on initial ticket creation (`null -> OPEN`); non-null on all subsequent transitions |
| `new_status` | `VARCHAR(16)` | `NOT NULL` | Target `TicketStatus` recorded by the event |
| `assigned_staff_id` | `BIGINT` | `NULL` | `REFERENCES users (id)` — snapshots the ticket's `assigned_staff_id` at transition time (`NULL` on `OPEN`, populated on `ASSIGNED` / reassignment / `IN_PROGRESS` / `RESOLVED`) |
| `changed_by` | `VARCHAR(100)` | `NOT NULL` | Actor identifier from `StatusChangedEvent.actor()` (formatted as `user:<userId>`) |
| `occurred_at` | `TIMESTAMPTZ` | `NOT NULL` | Event timestamp from `StatusChangedEvent.occurredAt()` |

### `CHECK` Constraints & Index
- `chk_maintenance_ticket_history_previous_status`: `previous_status IS NULL OR previous_status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED')`
- `chk_maintenance_ticket_history_new_status`: `new_status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED')`
- `idx_maintenance_ticket_history_ticket_occurred`: `(ticket_id, occurred_at DESC, id DESC)` — satisfies `MaintenanceTicketHistoryRepository.findByTicketIdOrderByOccurredAtDescIdDesc(ticketId)` via an ordered index scan without sorting.

---

## 5. Version Range Allocation & Baseline Compatibility

- **Reserved Version Band (`V35`–`V39`):** Milestone 2 partitioned Flyway version bands per sub-team (`V34` Offer, `V35`–`V39` Maintenance, `V50` Contract, `V61` Lead) to eliminate migration version collisions across parallel feature branches (`V37`–`V39` remain unused headroom).
- **Out-of-Order Execution:** [`application.yml`](../../../backend/src/main/resources/application.yml) sets `spring.flyway.out-of-order: true`, allowing parallel branches merged in any order (`V50` before `V36`, etc.) to apply cleanly on shared development databases while fresh environments execute `V1` -> `V61` strictly in version order.
- **Idempotency & Verification:** Both `V35` and `V36` use `CREATE TABLE IF NOT EXISTS` / `CREATE INDEX IF NOT EXISTS`. Clean-schema execution from `V1` through `V61` against a real PostGIS Testcontainer is verified on every integration test run via [`BaselineMigrationIT.java`](../../../backend/src/test/java/com/sakan/support/migration/BaselineMigrationIT.java) and [`AbstractIntegrationTest.java`](../../../backend/src/test/java/com/sakan/support/AbstractIntegrationTest.java).
