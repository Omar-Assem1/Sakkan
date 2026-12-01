# API, Lifecycle State Machine & Security Reference

Technical reference for all 8 Milestone 2 Maintenance endpoints, dual-layer Spring Security enforcement, role-scoped query rules, `TicketStatusTransitions` state machine, and Angular route RBAC.

---

## 1. REST Endpoint Reference

All endpoints require a valid HS256 Bearer JWT (`Authorization: Bearer <token>`). Authorization is enforced at **both** [`SecurityConfig.java`](../../../backend/src/main/java/com/sakan/common/security/SecurityConfig.java) (`authorizeHttpRequests`, evaluated before `@Valid` body binding so unauthorized roles receive `403` rather than `400`) and `@PreAuthorize` on [`MaintenanceTicketController.java`](../../../backend/src/main/java/com/sakan/maintenance/web/MaintenanceTicketController.java) and [`MaintenanceStaffController.java`](../../../backend/src/main/java/com/sakan/maintenance/web/MaintenanceStaffController.java). All error responses conform to RFC 7807 (`application/problem+json`, `ProblemDetail`).

| Method & Path | Allowed Roles (`SecurityConfig` + `@PreAuthorize`) | Request Body / Query Params | Success | Error Statuses (`ProblemDetail`) |
|---|---|---|---|---|
| `POST /api/maintenance/tickets` | `BUYER_TENANT` | `CreateMaintenanceTicketRequest`: `propertyId` (`>=1`), `category`, `priority`, `title` (`1..150`), `description` (`1..2000`), `preferredVisitTime` (`<=200`, nullable) | `201 Created` (`MaintenanceTicketResponse` + `Location` header) | `400` validation/enum error; `401` unauthenticated; `403` wrong role or no `ACTIVE` lease on `propertyId` (uniform `403` even if property does not exist to prevent ID enumeration) |
| `PATCH /api/maintenance/tickets/{id}/assign` | `OWNER`, `AGENT`, `ADMIN` | `AssignMaintenanceTicketRequest`: `staffId` (`>=1`) | `200 OK` (`MaintenanceTicketResponse`) | `400` invalid `staffId`, disabled user, or user lacks `MAINTENANCE_STAFF`; `401` unauthenticated; `403` wrong role or caller does not own/manage ticket's property; `404` ticket or target user not found; `409` status not in `{OPEN, ASSIGNED}` or reassigning to the same `staffId` |
| `PATCH /api/maintenance/tickets/{id}/start` | `MAINTENANCE_STAFF` | — | `200 OK` (`MaintenanceTicketResponse`) | `401` unauthenticated; `403` wrong role or caller is not `ticket.assignedStaffId`; `404` ticket not found; `409` status is not `ASSIGNED` |
| `PATCH /api/maintenance/tickets/{id}/resolve` | `MAINTENANCE_STAFF` | — | `200 OK` (`MaintenanceTicketResponse`) | `401` unauthenticated; `403` wrong role or caller is not `ticket.assignedStaffId`; `404` ticket not found; `409` status is not `IN_PROGRESS` |
| `GET /api/maintenance/tickets` | `BUYER_TENANT`, `OWNER`, `AGENT`, `MAINTENANCE_STAFF`, `ADMIN` | `propertyId`, `status`, `priority`, `category`, `sortBy` (`CREATED_AT`\|`PRIORITY`, default `CREATED_AT`), `sortDir` (`ASC`\|`DESC`, default `DESC`), `page` (default `0`), `size` (default `20`, clamped `1..100`) | `200 OK` (`PageResponse<MaintenanceTicketResponse>`) | `400` malformed filter/enum/number param; `401` unauthenticated; `403` out-of-scope `propertyId` filter |
| `GET /api/maintenance/tickets/{id}` | `BUYER_TENANT`, `OWNER`, `AGENT`, `MAINTENANCE_STAFF`, `ADMIN` | — | `200 OK` (`MaintenanceTicketResponse`) | `401` unauthenticated; `403` ticket outside caller's visibility scope; `404` ticket not found |
| `GET /api/maintenance/tickets/{id}/history` | `BUYER_TENANT`, `OWNER`, `AGENT`, `MAINTENANCE_STAFF`, `ADMIN` | — | `200 OK` (`List<MaintenanceTicketHistoryResponse>` ordered `occurredAt DESC, id DESC`) | `401` unauthenticated; `403` ticket outside caller's visibility scope; `404` ticket not found |
| `GET /api/maintenance/staff` | `OWNER`, `AGENT`, `ADMIN` | — | `200 OK` (`List<MaintenanceStaffOptionResponse>`: `{ id, username }` sorted `username ASC`, max `200`) | `401` unauthenticated; `403` caller is `BUYER_TENANT` or `MAINTENANCE_STAFF` |

> **Ownership-Before-State Guard & Zero-PII Staff Contract:** On `assign`, `start`, and `resolve`, [`MaintenanceTicketServiceImpl`](../../../backend/src/main/java/com/sakan/maintenance/service/MaintenanceTicketServiceImpl.java) verifies property management / staff assignment **before** evaluating status transitions or staff eligibility so unauthorized callers never probe internal ticket state via `400`/`409` responses. [`MaintenanceStaffOptionResponse`](../../../backend/src/main/java/com/sakan/maintenance/dto/MaintenanceStaffOptionResponse.java) exposes strictly `id` and `username` (omitting email and phone).

---

## 2. Role-Based Visibility, Query Guards & Sorting

### Visibility & Action Matrix

| Role | Ticket Creation (`POST`) | Default Read Scope (`GET /tickets`, `/{id}`, `/{id}/history`) | `propertyId` Query Filter Guard (`GET /tickets?propertyId=X`) | Lifecycle Mutations & Staff Lookup |
|---|---|---|---|---|
| `BUYER_TENANT` | Allowed only if holding an `ACTIVE` rental contract on `propertyId` | Own submitted tickets (`tenantId == actor.id`) | Allowed if holding an `ACTIVE` contract on `X` **or** having previously submitted a ticket on `X`; otherwise `403` | None (`403` on `/staff`, `/assign`, `/start`, `/resolve`) |
| `OWNER` | `403` | Tickets on properties where `ownerId == actor.id` (short-circuits to empty page if managing `0` properties) | Allowed only if `ownerId == actor.id` (or `agentId == actor.id`); otherwise `403` | `GET /staff`; `PATCH /{id}/assign` on owned properties (`OPEN` or `ASSIGNED`) |
| `AGENT` | `403` | Tickets on properties where `agentId == actor.id` (short-circuits to empty page if managing `0` properties) | Allowed only if `agentId == actor.id` (or `ownerId == actor.id`); otherwise `403` | `GET /staff`; `PATCH /{id}/assign` on assigned properties (`OPEN` or `ASSIGNED`) |
| `MAINTENANCE_STAFF` | `403` | Tickets where `assignedStaffId == actor.id` | Allowed only if at least one ticket on `X` has `assignedStaffId == actor.id`; otherwise `403` | `PATCH /{id}/start` (`ASSIGNED -> IN_PROGRESS`) and `PATCH /{id}/resolve` (`IN_PROGRESS -> RESOLVED`) when `assignedStaffId == actor.id` |
| `ADMIN` | `403` | All tickets across all properties | Unrestricted across all properties | `GET /staff`; `PATCH /{id}/assign` on any property (`OPEN` or `ASSIGNED`) |

### Severity-Ordered `PRIORITY` Sorting & Pagination
- **Pagination Clamping:** `page` is normalized via `Math.max(page, 0)`; `size` defaults to `20` when `< 1` and is capped at `100`.
- **Sorting (`MaintenanceTicketSortBy`):**
  - `CREATED_AT` (default `DESC`): orders by `createdAt ASC|DESC, id DESC`.
  - `PRIORITY`: orders by numeric severity rank via a JPA Criteria `CASE` expression (`URGENT = 4`, `HIGH = 3`, `MEDIUM = 2`, `LOW = 1`, `otherwise = 0`) in `ASC` or `DESC` order, tie-broken deterministically by `createdAt DESC, id DESC`.
  - The `orderBy` clause is guarded away from `Long`/`long` result types so Spring Data JPA pagination `COUNT(*)` queries execute cleanly on PostgreSQL without `GROUP BY`/`ORDER BY` conflicts.

---

## 3. Lifecycle State Machine (`TicketStatusTransitions`)

Defined in [`TicketStatusTransitions.java`](../../../backend/src/main/java/com/sakan/maintenance/domain/TicketStatusTransitions.java) using `com.sakan.common.statemachine.StatusTransitions` and executed through `StatusTransitionService`. Every mutating operation acquires a PostgreSQL row lock via `MaintenanceTicketRepository.findByIdForUpdate` (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) and flushes within the transaction.

### 4x4 Transition Matrix

| Current \ Target | `OPEN` | `ASSIGNED` | `IN_PROGRESS` | `RESOLVED` |
|---|---|---|---|---|
| **`OPEN`** | `409 Conflict` | **Allowed** (`PATCH /{id}/assign` by `OWNER`/`AGENT`/`ADMIN`) | `409 Conflict` | `409 Conflict` |
| **`ASSIGNED`** | `409 Conflict` | **Allowed — Reassignment** (`PATCH /{id}/assign` to a *different* enabled `staffId`; same `staffId` -> `409 Conflict`) | **Allowed** (`PATCH /{id}/start` by assigned `MAINTENANCE_STAFF`) | `409 Conflict` |
| **`IN_PROGRESS`** | `409 Conflict` | `409 Conflict` | `409 Conflict` | **Allowed** (`PATCH /{id}/resolve` by assigned `MAINTENANCE_STAFF`) |
| **`RESOLVED`** | `409 Conflict` | `409 Conflict` | `409 Conflict` | `409 Conflict` (terminal) |

Every accepted creation or transition publishes a `StatusChangedEvent("MaintenanceTicket", id, previousStatus, newStatus, "user:" + actorId, occurredAt)` recorded synchronously in `maintenance_ticket_history`.

---

## 4. Frontend Route RBAC & Embedded Modal Entry Points

Configured in [`app.routes.ts`](../../../frontend/src/app/app.routes.ts) and [`maintenance.routes.ts`](../../../frontend/src/app/features/maintenance/maintenance.routes.ts) using Angular `canMatch` `roleGuard` exclusively (matching repository RBAC conventions in [`SCRUM-65-rbac-decisions.md`](../../rbac/SCRUM-65-rbac-decisions.md)):

| Route / Entry Point | Guard / Visibility Condition | Component & Mode |
|---|---|---|
| `/maintenance` (supports optional `?propertyId=`) | `canMatch: [roleGuard('BUYER_TENANT', 'OWNER', 'AGENT', 'MAINTENANCE_STAFF', 'ADMIN')]` | `MaintenanceTicketsComponent` (routed Listing 16 + `TicketHistoryPanelComponent` drawer) |
| `/maintenance/new` (supports optional `?propertyId=`) | `canMatch: [roleGuard('BUYER_TENANT')]` | `SubmitTicketFormComponent` (routed Form 15) |
| `/maintenance/new/:propertyId` | `canMatch: [roleGuard('BUYER_TENANT')]` | `SubmitTicketFormComponent` (routed Form 15 with locked `propertyId` param) |
| Property Detail (`/listings/:id`) — **Report Maintenance Issue** modal | Authenticated `BUYER_TENANT` | `PropertyDetailComponent` hosting `<app-submit-ticket-form [propertyIdInput]="prop.id" [embedded]="true" />` |
| Property Detail (`/listings/:id`) — **Maintenance Tickets** modal | `OWNER`/`AGENT` managing the listing, authenticated `BUYER_TENANT`, or `ADMIN` | `PropertyDetailComponent` hosting `<app-maintenance-tickets [propertyIdInput]="prop.id" [embedded]="true" />` (switches to Form 15 modal on `requestNewTicket`) |
| My Properties (`/properties/mine`) — **Maintenance Tickets** modal | `OWNER` or `AGENT` per managed card | `MyPropertiesComponent` hosting `<app-maintenance-tickets [propertyIdInput]="prop.id" [embedded]="true" />` |
