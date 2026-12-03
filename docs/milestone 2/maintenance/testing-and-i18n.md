# Testing Inventory, Localization & Reproducible Verification

Test coverage, EN/AR localization parity, RTL styling rules, and CLI verification commands for the Milestone 2 Property Maintenance module.

---

## 1. Backend Test Inventory (`com.sakan.maintenance`)

All 9 Maintenance test classes (`72` `@Test` / `@ParameterizedTest` methods) reside under [`backend/src/test/java/com/sakan/maintenance/`](../../../backend/src/test/java/com/sakan/maintenance). Integration suites extend [`AbstractIntegrationTest`](../../../backend/src/test/java/com/sakan/support/AbstractIntegrationTest.java) (inheriting `@IntegrationTest` / `@Tag("integration")` against a real PostGIS Testcontainer) and carry `@RegressionTest` (`@Tag("regression")`).

| Test Class | Layer & JUnit Tags | Test Methods | Key Invariants Verified |
|---|---|---|---|
| [`MaintenanceTicketServiceTest`](../../../backend/src/test/java/com/sakan/maintenance/service/MaintenanceTicketServiceTest.java) | Service (`@UnitTest`) | 6 (`4 @Test`, `2 @ParameterizedTest`) | Active-lease ticket creation with/without `preferredVisitTime`, title/description trimming and blank `preferredVisitTime -> null` normalization, all 7 categories & 4 priorities, initial `StatusChangedEvent` publication, and `403` `ForbiddenOperationException` when no active contract exists |
| [`MaintenanceTicketLifecycleServiceTest`](../../../backend/src/test/java/com/sakan/maintenance/service/MaintenanceTicketLifecycleServiceTest.java) | Service (`@UnitTest`) | 21 (`17 @Test`, `4 @ParameterizedTest`) | Full `4x4` `TicketStatusTransitions` matrix, owner/agent/admin assignment, reassignment to different staff, same-staff `409` rejection, ownership-before-status `403` ordering, disabled/non-staff `400`, missing ticket/staff `404`, and assigned-staff-only `start`/`resolve` |
| [`MaintenanceTicketHistoryListenerTest`](../../../backend/src/test/java/com/sakan/maintenance/service/MaintenanceTicketHistoryListenerTest.java) | Event Listener (`@UnitTest`) | 6 (`5 @Test`, `1 @ParameterizedTest`) | Creation (`null -> OPEN`), assignment, reassignment, `start`, and `resolve` history snapshots (`assignedStaffId`, `changedBy`, `occurredAt`), plus ignoring foreign `entityType` events |
| [`MaintenanceTicketQueryServiceTest`](../../../backend/src/test/java/com/sakan/maintenance/service/MaintenanceTicketQueryServiceTest.java) | Service (`@UnitTest`) | 11 (`11 @Test`) | Scoped `getTicketById` and `getTicketHistory` (`404` missing, `403` out-of-scope without querying history), zero-property manager short-circuit, non-positive `propertyId` `400` rejection, multi-role `OWNER + BUYER_TENANT` and `OWNER + MAINTENANCE_STAFF` union scopes, `propertyId` filter guard, and pagination mapping |
| [`MaintenanceStaffQueryServiceTest`](../../../backend/src/test/java/com/sakan/maintenance/service/MaintenanceStaffQueryServiceTest.java) | Service (`@UnitTest`) | 2 (`2 @Test`) | Ordered mapping of enabled `MAINTENANCE_STAFF` options (`{ id, username }`) and empty-list handling |
| [`MaintenanceTicketControllerIT`](../../../backend/src/test/java/com/sakan/maintenance/web/MaintenanceTicketControllerIT.java) | Web + DB (`@IntegrationTest`, `@RegressionTest`) | 6 (`3 @Test`, `3 @ParameterizedTest`) | End-to-end `POST /api/maintenance/tickets`: `201` with `Location` header & DB row, `401` anonymous, `403` wrong role before validation, `403` missing/inactive contract or non-existent property, and `400` invalid payloads |
| [`MaintenanceTicketLifecycleControllerIT`](../../../backend/src/test/java/com/sakan/maintenance/web/MaintenanceTicketLifecycleControllerIT.java) | Web + DB (`@IntegrationTest`, `@RegressionTest`) | 9 (`6 @Test`, `3 @ParameterizedTest`) | Full HTTP lifecycle (`OPEN -> ASSIGNED -> ASSIGNED -> IN_PROGRESS -> RESOLVED` + admin assign), illegal transition `409`, `401` anonymous, `403` wrong role / unrelated manager / non-assignee staff, `404` unknown IDs, and `400` invalid/disabled/non-staff candidate |
| [`MaintenanceTicketHistoryAndVisibilityIT`](../../../backend/src/test/java/com/sakan/maintenance/web/MaintenanceTicketHistoryAndVisibilityIT.java) | Web + DB (`@IntegrationTest`, `@RegressionTest`) | 8 (`7 @Test`, `1 @ParameterizedTest`) | 5-entry ordered lifecycle history (`occurredAt DESC, id DESC`), foreign event isolation, `401` anonymous on all `GET` endpoints, strict 5-role and multi-role `OWNER + BUYER_TENANT` union visibility without cross-tenant leaks, `propertyId` filter guards, severity-ordered `PRIORITY` sorting (`URGENT > HIGH > MEDIUM > LOW`), and `400` invalid enum or non-positive `propertyId` params |
| [`MaintenanceStaffControllerIT`](../../../backend/src/test/java/com/sakan/maintenance/web/MaintenanceStaffControllerIT.java) | Web + DB (`@IntegrationTest`, `@RegressionTest`) | 3 (`3 @Test`) | `GET /api/maintenance/staff` for `OWNER`/`AGENT`/`ADMIN` returning sorted enabled staff with strictly `{ id, username }` (asserting absence of `email`/`phone`), `403` for `BUYER_TENANT`/`MAINTENANCE_STAFF`, and `401` anonymous |

### Cross-Cutting Security, Tag & Migration Meta-Tests

| Test Class | Tags | Test Declarations | Relevance to Maintenance |
|---|---|---|---|
| [`NoAccidentalPermitAllIT`](../../../backend/src/test/java/com/sakan/common/security/NoAccidentalPermitAllIT.java) | `@IntegrationTest`, `@RegressionTest` | 4 (`3 @Test`, `1 @ParameterizedTest`) | Reflectively scans every registered Spring MVC handler (including all 8 `/api/maintenance/**` endpoints) and asserts each returns `401` to anonymous callers and carries `@PreAuthorize` |
| [`RbacEndpointMatrixIT`](../../../backend/src/test/java/com/sakan/common/security/RbacEndpointMatrixIT.java) | `@IntegrationTest`, `@RegressionTest` | 5 (`3 @Test`, `2 @ParameterizedTest`) | Verifies global `application/problem+json` `401` and `403`-before-validation filter chain contracts |
| [`TestTagAnnotationsTest`](../../../backend/src/test/java/com/sakan/support/tags/TestTagAnnotationsTest.java) | `@UnitTest` | 5 (`5 @Test`) | Verifies `@UnitTest`, `@IntegrationTest`, and `@RegressionTest` JUnit 5 `@Tag` composition and `@Inherited` propagation |
| [`BaselineMigrationIT`](../../../backend/src/test/java/com/sakan/support/migration/BaselineMigrationIT.java) | `@IntegrationTest` | 3 (`3 @Test`) | Verifies clean Flyway migration execution (`V1` through `V61`, including `V35` and `V36`) and reference seeds on PostGIS |

---

## 2. Frontend Test Inventory (Vitest + Angular TestBed)

Executed via `@angular/build:unit-test` (Vitest `^5.0.0` + `jsdom`). Full frontend suite stands at **42 spec files / 269 passing `it()` tests**.

### Maintenance Feature Specs (`40` tests)

| Spec File | `it()` Count | Key Scenarios Verified |
|---|---|---|
| [`maintenance.service.spec.ts`](../../../frontend/src/app/features/maintenance/services/maintenance.service.spec.ts) | 8 | HTTP verbs, URLs, query param serialization (`listTickets`), request bodies, and response mapping across `submitTicket`, `listTickets`, `getTicketById`, `getTicketHistory`, `assignTicket`, `startTicket`, `resolveTicket`, and `listAvailableStaff` |
| [`submit-ticket-form.component.spec.ts`](../../../frontend/src/app/features/maintenance/submit-ticket-form/submit-ticket-form.component.spec.ts) | 9 | Routed vs. embedded modal mode, `?propertyId=` query/route prefill, required/maxlength/positive-ID validation, `201` submission banner & `ticketCreated` output, `403`/`400` error mapping, and logical RTL classes |
| [`maintenance-tickets.component.spec.ts`](../../../frontend/src/app/features/maintenance/maintenance-tickets/maintenance-tickets.component.spec.ts) | 16 | 5-role action matrix across all 4 statuses, filter/severity-sort/pagination params & page reset, invalid `propertyId` filter validation (`0`, `-5`, `1.5`), embedded `propertyIdInput` lock and full state reset on in-place property switch, in-flight request cancellation, staff dropdown assign/reassign (excluding current assignee), staff `start`/`resolve`, `409` auto-reload, **View History** across all 5 roles, live history refresh after `assign`/`start`/`resolve`, Arabic `'ar'` `DatePipe` rendering, and RTL class check |
| [`ticket-history-panel.component.spec.ts`](../../../frontend/src/app/features/maintenance/ticket-history-panel/ticket-history-panel.component.spec.ts) | 7 | Newest-first timeline rendering (`Created`, `Reassigned` with resolved staff username and `#id` fallback, `In Progress`, `Resolved`), re-fetch on `refreshVersion` and `ticket` change, empty state, `403`/`404`/`500` localized alerts + Retry recovery, close/backdrop/capture-phase `Escape` (`stopPropagation`), Arabic `'ar'` `DatePipe` rendering, and RTL class check |

### Touched Shared & Integration Specs (`39` tests)

| Spec File | `it()` Count | Maintenance Integration Verified |
|---|---|---|
| [`app.routes.rbac.spec.ts`](../../../frontend/src/app/app.routes.rbac.spec.ts) | 9 | `/maintenance` allowed for all 5 authenticated roles, `/maintenance/new` restricted to `BUYER_TENANT`, and unauthenticated redirect behavior |
| [`navbar.component.spec.ts`](../../../frontend/src/app/shared/components/navbar/navbar.component.spec.ts) | 8 | Role-gated Maintenance navigation link (`NAV.MAINTENANCE`) visibility across authenticated vs. anonymous states |
| [`property-detail.component.spec.ts`](../../../frontend/src/app/features/properties/property-detail/property-detail.component.spec.ts) | 12 | **Report Maintenance Issue** and **Maintenance Tickets** gated to `purpose: 'RENT'` for `BUYER_TENANT` (hidden on `SALE`), always available to managing `OWNER`/`AGENT` and `ADMIN`, seamless switch from Listing 16 modal to Form 15 modal, and dismissible ticket confirmation banner |
| [`my-properties.component.spec.ts`](../../../frontend/src/app/features/properties/my-properties/my-properties.component.spec.ts) | 10 | Per-card **Maintenance Tickets** modal opening, `propertyIdInput` binding, and Escape/backdrop dismissal |

---

## 3. Localization (`en.json` / `ar.json`) & Logical RTL Compliance

- **Translation Bundles:** [`en.json`](../../../frontend/public/assets/i18n/en.json) and [`ar.json`](../../../frontend/public/assets/i18n/ar.json) define `NAV.MAINTENANCE` (`"Maintenance"` / `"الصيانة"`) and the `MAINTENANCE` namespace (**124 leaf keys** organized under `CATEGORIES`, `PRIORITIES`, `STATUSES`, `SORT`, `FORM`, `PROPERTY_ENTRY`, `LIST`, `HISTORY`, and `ERRORS`) with **100% recursive key parity**, zero unused keys, and zero hardcoded English strings in component templates.
- **Directional Symbols & Localized Dates:** `MAINTENANCE.HISTORY.ARROW` resolves to `"→"` in English and `"←"` in Arabic so status transition badges flow naturally in both LTR and RTL reading directions. [`app.config.ts`](../../../frontend/src/app/app.config.ts) registers `@angular/common/locales/ar` via `registerLocaleData(localeAr)`, and both `MaintenanceTicketsComponent` and `TicketHistoryPanelComponent` bind `DatePipe` reactively to `LanguageService.currentLang()` (`'ar'` vs. `'en-US'`).
- **Logical Tailwind CSS v4 Utilities (`FR-12`, `NFR-06`):** All Maintenance components (`SubmitTicketFormComponent`, `MaintenanceTicketsComponent`, `TicketHistoryPanelComponent`) and modal wrappers use strictly logical CSS properties (`ps-*`, `pe-*`, `ms-*`, `me-*`, `border-s-*`, `text-start`, `end-0`, `-start-*`). Physical directional classes (`ml-*`, `mr-*`, `pl-*`, `pr-*`, `left-*`, `right-*`, `text-left`, `text-right`, `border-l`, `border-r`) are banned and guarded by automated regex assertions in unit specs.

---

## 4. Reproducible Verification Commands

### Backend (Maven + Testcontainers PostgreSQL/PostGIS)
```bash
# Fast unit tests only (@UnitTest, no Docker required)
./backend/mvnw -B -f backend/pom.xml test -Dgroups=unit

# Targeted Maintenance unit + integration + global permitAll security gate (requires Docker)
./backend/mvnw -B -f backend/pom.xml test \
  -Dtest="Maintenance*Test,Maintenance*IT,NoAccidentalPermitAllIT"

# Full backend verification + JaCoCo >= 60% coverage gate
./backend/mvnw -B -f backend/pom.xml verify
```

### Frontend (Angular 22 + Vitest + ESLint)
```bash
# Run all 42 Vitest unit spec files (269 tests)
cd frontend && CI=true npx ng test --watch=false

# Run angular-eslint + typescript-eslint
cd frontend && CI=true npm run lint

# Verify production bundle compilation and lazy chunk budgets
cd frontend && CI=true npm run build
```
