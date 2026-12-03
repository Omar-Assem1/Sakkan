# Milestone 2 — Property Maintenance Module (`com.sakan.maintenance`)

End-to-end documentation for the Milestone 2 Property Maintenance workflow (`SKN-47` through `SKN-50`, QA & documentation `SCRUM-263`). The module enables tenants with an active rental contract to submit maintenance tickets, allows property owners, assigned agents, and administrators to assign or reassign enabled maintenance staff, lets assigned staff progress tickets to resolution, and provides role-scoped visibility and chronological status audit trails across English (LTR) and Arabic (RTL) interfaces.

---

## 1. Story-to-Requirement Traceability

| Jira Story | Feature / Epic | Requirements | Delivered Scope | Primary Artifacts |
|---|---|---|---|---|
| `SCRUM-185` | `SKN-47` | `FR-35` | Active-lease-gated ticket creation (`POST /api/maintenance/tickets`), `MaintenanceTicket` domain model, `V35` schema, and `ActiveLeaseLookup` port | [`MaintenanceTicketController.java`](../../../backend/src/main/java/com/sakan/maintenance/web/MaintenanceTicketController.java), [`V35__create_maintenance_ticket_table.sql`](../../../backend/src/main/resources/db/migration/V35__create_maintenance_ticket_table.sql) |
| `SCRUM-190` | `SKN-48` | `FR-36`, `FR-37` | Staff assignment/reassignment (`PATCH /{id}/assign`), work start (`PATCH /{id}/start`), resolution (`PATCH /{id}/resolve`), `TicketStatusTransitions`, and `FOR UPDATE` row locking | [`TicketStatusTransitions.java`](../../../backend/src/main/java/com/sakan/maintenance/domain/TicketStatusTransitions.java), [`MaintenanceTicketServiceImpl.java`](../../../backend/src/main/java/com/sakan/maintenance/service/MaintenanceTicketServiceImpl.java) |
| `SCRUM-195` | `SKN-49` | `FR-38` | Synchronous `StatusChangedEvent` audit listener, `V36` history table, and role-scoped read endpoints (`GET /api/maintenance/tickets`, `GET /{id}`, `GET /{id}/history`) with severity-ordered `PRIORITY` sorting | [`MaintenanceTicketHistoryListener.java`](../../../backend/src/main/java/com/sakan/maintenance/service/MaintenanceTicketHistoryListener.java), [`V36__create_maintenance_ticket_history_table.sql`](../../../backend/src/main/resources/db/migration/V36__create_maintenance_ticket_history_table.sql) |
| `SCRUM-202` | `SKN-50` | `FR-35`–`FR-38`, `FR-12`, `NFR-06` | Angular Form 15 (`SubmitTicketFormComponent`), Listing 16 (`MaintenanceTicketsComponent`), `TicketHistoryPanelComponent`, Property Detail & My Properties modals, PII-free `GET /api/maintenance/staff`, and EN/AR logical-RTL UI | [`frontend/src/app/features/maintenance/`](../../../frontend/src/app/features/maintenance), [`MaintenanceStaffController.java`](../../../backend/src/main/java/com/sakan/maintenance/web/MaintenanceStaffController.java) |
| `SCRUM-263` | QA & Docs | `FR-35`–`FR-38`, `FR-12`, `NFR-06` | OpenAPI 3.0.1 contract audit & sync, regression verification, and Milestone 2 module documentation | [`docs/openapi.json`](../../openapi.json), `./*.md` |

---

## 2. Architecture & Cross-Module Isolation

`com.sakan.maintenance` owns only `MaintenanceTicketRepository` and `MaintenanceTicketHistoryRepository` and **never injects another module's Spring Data repository**. All cross-module reads and audit notifications flow through narrow local port interfaces and Spring application events:

| Boundary | Maintenance Port / Component | Adapter / Shared Mechanism | Upstream Collaborator | Purpose |
|---|---|---|---|---|
| Active Lease Verification | [`ActiveLeaseLookup`](../../../backend/src/main/java/com/sakan/maintenance/service/ActiveLeaseLookup.java) | [`ContractServiceActiveLeaseLookup`](../../../backend/src/main/java/com/sakan/maintenance/service/ContractServiceActiveLeaseLookup.java) | `ContractService.findActiveContract(tenantId, propertyId)` | Confirms caller holds an `ACTIVE` lease on `propertyId` during submission and tenant `propertyId` filtering |
| Listing Ownership & Management | [`PropertyOwnershipLookup`](../../../backend/src/main/java/com/sakan/maintenance/service/PropertyOwnershipLookup.java) | [`PropertyServiceOwnershipLookup`](../../../backend/src/main/java/com/sakan/maintenance/service/PropertyServiceOwnershipLookup.java) | `PropertyService.findOwnership` & `findManagedPropertyIds` | Verifies whether an `OWNER` or assigned `AGENT` manages a property during assignment and scoped reads |
| Staff Eligibility & Picker Options | [`MaintenanceStaffLookup`](../../../backend/src/main/java/com/sakan/maintenance/service/MaintenanceStaffLookup.java) | [`UserServiceMaintenanceStaffLookup`](../../../backend/src/main/java/com/sakan/maintenance/service/UserServiceMaintenanceStaffLookup.java) | `UserService.findById` & `UserService.search` | Validates target user is enabled with `MAINTENANCE_STAFF` role and supplies alphabetical `{ id, username }` options |
| Transactional Status Audit Trail | [`MaintenanceTicketHistoryListener`](../../../backend/src/main/java/com/sakan/maintenance/service/MaintenanceTicketHistoryListener.java) | `StatusTransitionService` + `StatusChangedEvent` (`com.sakan.common`) | Synchronous Spring `@EventListener` | Filters `entityType == "MaintenanceTicket"` inside the caller's `@Transactional` boundary so ticket mutations and history rows commit or roll back atomically |

---

## 3. Documentation & Artifact Index

### Module Guides & OpenAPI Contract
- [Flyway Schema & Migration Notes](./flyway-migrations.md) — `V35` and `V36` schemas, constraints, indexes, `SCRUM-190` locking rationale, and `V35`–`V39` version allocation.
- [REST API, State Machine & Security Reference](./api-and-security.md) — 8 endpoints, dual-layer RBAC (`SecurityConfig` + `@PreAuthorize`), role visibility/action matrix, `TicketStatusTransitions` 4x4 matrix, and Angular route guards.
- [Testing Inventory, Localization & Verification](./testing-and-i18n.md) — Backend `@UnitTest`/`@IntegrationTest`/`@RegressionTest` suites, Vitest specs, EN/AR key parity, RTL rules, and reproducible CLI commands.
- [Published OpenAPI 3.0.1 Specification (`docs/openapi.json`)](../../openapi.json) — Canonical API contract covering all `/api/maintenance/*` paths and schemas.

### Design & Flow Diagrams (`./diagrams/`)
- **SKN-47 (`SCRUM-185`) — Submit Maintenance Ticket:** [Use Case](./diagrams/SKN-47%20use%20case.png) | [Sequence](./diagrams/SKN-47%20sequence.png)
- **SKN-48 (`SCRUM-190`) — Assign Staff & Progress Lifecycle:** [Use Case](./diagrams/SKN-48%20use%20case.png) | [Sequence](./diagrams/SKN-48%20sequence.png)
- **SKN-49 (`SCRUM-195`) — Ticket Status History & Scoped Visibility:** [Use Case](./diagrams/SKN-49%20use%20case.png) | [Sequence](./diagrams/SKN-49%20sequence.png)
- **SKN-50 (`SCRUM-202`) — Angular Maintenance Screens & Modals:** [Use Case](./diagrams/SKN-50%20use%20case.png) | [Sequence](./diagrams/SKN-50%20sequence.png)
