# Flyway Migration Notes — Contracts & Payments (`SCRUM-157` / `SCRUM-158` & `SCRUM-164` / `SCRUM-166`)

## Migration Numbering (M5 Range: `V50`–`V59`)

No version clashes exist across the repository's 17 Flyway migrations (`V1`, `V2`, `V10`, `V11`, `V20`–`V22`, `V30`–`V36`, `V50`, `V51`, `V61`).

---

## `V50__create_contract_table.sql`

Creates the `contract` table supporting `FR-30` and `FR-31` (creating a `DRAFT` rental contract from an `ACCEPTED` offer).

| Column | Type | Constraints | Notes |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Surrogate key |
| `offer_id` | `BIGINT` | `NOT NULL`, `UNIQUE (offer_id)` (`uq_contract_offer_id`) | Enforces one contract per accepted offer even under concurrent requests |
| `property_id` | `BIGINT` | `NOT NULL` | Target rental property |
| `owner_id` | `BIGINT` | `NOT NULL` | Real property owner/lessor ID (never overwritten by an `AGENT` creator) |
| `tenant_id` | `BIGINT` | `NOT NULL` | Offer buyer / tenant ID |
| `start_date` | `DATE` | `NOT NULL` | Contract start date |
| `end_date` | `DATE` | `NOT NULL`, `CHECK (end_date > start_date)` (`chk_contract_date_range`) | Contract end date strictly after `start_date` |
| `monthly_rent` | `NUMERIC(14, 2)` | `NOT NULL`, `CHECK (monthly_rent > 0)` (`chk_contract_monthly_rent_positive`) | Stored as exact decimal (`BigDecimal`) |
| `currency` | `VARCHAR(3)` | `NOT NULL`, `CHECK (currency IN ('EGP', 'USD'))` (`chk_contract_currency`) | ISO currency code |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'DRAFT'`, `CHECK (status IN ('DRAFT', 'ACTIVE', 'COMPLETED', 'TERMINATED'))` (`chk_contract_status`) | Contract lifecycle state |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Creation timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Last update timestamp |

### Indexes (`V50`)
- `idx_contract_owner_status` on `contract (owner_id, status)` — supports owner "My Contracts" queries.
- `idx_contract_tenant_property_status` on `contract (tenant_id, property_id, status)` — supports tenant "My Contracts" and maintenance's active-lease check (`findActiveContract`).

### Notes (`V50`)
- Foreign keys to `offer`, `property`, and `users` were intentionally deferred when `V50` was first authored before `V34` (`offer`) merged; `ContractService` validates offer existence/status via `OfferService` and property ownership via `PropertyService`. Adding DB-level FKs later should be done in a new forward migration (never editing `V50`, since Flyway checksums are immutable).

---

## `V51__create_payment_table.sql`

Creates the `payment` table supporting `FR-32`, `FR-33`, and `FR-34` (monthly payment schedule generation on contract activation, payment recording, overdue transition, and payment history).

| Column | Type | Constraints | Notes |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Surrogate key |
| `contract_id` | `BIGINT` | `NOT NULL`, `FOREIGN KEY (contract_id) REFERENCES contract (id)` (`fk_payment_contract`) | Parent rental contract |
| `period_start` | `DATE` | `NOT NULL`, `UNIQUE (contract_id, period_start)` (`uq_payment_contract_period_start`) | Prevents duplicate installments for the same billing period |
| `period_end` | `DATE` | `NOT NULL`, `CHECK (period_end >= period_start)` (`chk_payment_period_range`) | End of billing period (capped at contract `end_date`) |
| `due_date` | `DATE` | `NOT NULL` | Installment due date (set to `period_start`) |
| `amount` | `NUMERIC(14, 2)` | `NOT NULL`, `CHECK (amount > 0)` (`chk_payment_amount_positive`) | Exact decimal installment amount |
| `currency` | `VARCHAR(3)` | `NOT NULL`, `CHECK (currency IN ('EGP', 'USD'))` (`chk_payment_currency`) | Matches contract currency |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'PENDING'`, `CHECK (status IN ('PENDING', 'PAID', 'OVERDUE'))` (`chk_payment_status`) | Installment lifecycle state |
| `paid_at` | `TIMESTAMPTZ` | `CHECK ((status = 'PAID') = (paid_at IS NOT NULL))` (`chk_payment_paid_at_consistency`) | Guarantees `paid_at` is set if and only if `status = 'PAID'` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Creation timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Last update timestamp |

### Indexes (`V51`)
- `idx_payment_status_due_date` on `payment (status, due_date)` — supports the idempotent scheduled overdue job (`status = 'PENDING' AND due_date < today`).
- `idx_payment_contract_id` on `payment (contract_id)` — supports contract schedule lookups and payment history filtering by contract.
