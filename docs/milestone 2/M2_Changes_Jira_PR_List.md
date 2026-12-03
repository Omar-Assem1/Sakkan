# Milestone 2 — Changes & Refactoring, Jira Walkthrough, and PR List

## 1. Key Architecture Changes & Refactoring (M2)
- **Lead Schema & Endpoint Unification (`SKN-53` / `SCRUM-211` + `SCRUM-217`):**
  - Unified FR-39 (`POST /api/leads`, `V61__create_lead_table.sql` with `interested_user_id` and `channel = WHATSAPP`) and FR-40 (`GET /api/leads`, `PATCH /api/leads/{id}/status` using `StatusTransitionService` for `NEW -> CONTACTED -> CLOSED`).
  - Fixed M1 `PropertyService.listMine` null-actor `NullPointerException` by returning `ForbiddenOperationException` (`403`) with a `@RegressionTest` (`SCRUM-223`).
- **Centralised API Localisation (`SKN-58` / `SCRUM-240`):**
  - Extracted `AcceptLanguageResolver` from `LocationService` into `com.sakan.common.i18n` so `LocationService`, `PropertyService`, `OfferService`, and `ContractService` share identical `Accept-Language` (`q=` weights, fallback to English) handling.
  - Added batch `LocalisedCatalogLookup` (`JdbcTemplate`) to populate `locationName` and `amenityNames` on `PropertyResponse`, `PropertySummaryResponse`, `OfferResponse`, and `ContractResponse` without N+1 queries.
- **Property Detail Endpoint & Entry Points (`SKN-59` / `SCRUM-244`):**
  - Extended `PropertyResponse` and `PropertyService.getById` to include ordered `images` (`PropertyImageResponse`) and resolved `contactPhone` (assigned agent phone, falling back to owner phone).
  - Updated Angular `PropertyDetailComponent` with role-gated **Make Offer** modal (`OfferService.submitOffer` -> `POST /api/offers`), **Contact via WhatsApp** availability check (`contactPhone`), **Request Viewing**, and strictly logical RTL-safe Tailwind CSS classes.

## 2. Jira Walkthrough (M2 — M2 Work Package, Epic `SCRUM-135`)
- **`SKN-53` (`SCRUM-217`) — Leads inbox and status update (18h):**
  - `SCRUM-218`: Leads listing endpoint filtered by owner/agent
  - `SCRUM-219`: Lead status update endpoint (`NEW -> CONTACTED -> CLOSED`)
  - `SCRUM-220`: Angular Leads Inbox (`/leads`)
  - `SCRUM-221`: Ownership & RBAC tests (`LeadOwnershipIT`, `LeadSecurityTest`)
  - `SCRUM-222`: Regression tags, OpenAPI (`docs/openapi.json`), Flyway docs, Confluence
  - `SCRUM-223`: M1 defect fix (`PropertyService.listMine` null-actor guard) + regression test
- **`SKN-58` (`SCRUM-240`) — Localised API data (10h):**
  - Subtask 1: `Accept-Language` handling for location and amenity names in responses
  - Subtask 2: Unit and integration tests (`AcceptLanguageResolverTest`, `LocalisedCatalogLookupTest`, `LocalisedResponseTest`, `LocalisedServicesTest`, `LocalisedApiResponsesIT`)
  - Subtask 3: Regression tags, OpenAPI, Flyway notes, Confluence
- **`SKN-59` (`SCRUM-244`) — Property detail page with entry points (26h):**
  - Subtask 1: Property detail endpoint (`images`, `status`, `contactPhone`)
  - Subtask 2: Angular detail page (gallery, status, Contact via WhatsApp, Make Offer, Request Viewing)
  - Subtask 3: Unit and integration tests (`PropertyDetailEndpointTest`, `PropertyDetailIT`, `offer.service.spec.ts`, `property-detail.component.spec.ts`)
  - Subtask 4: Regression tags, OpenAPI, Flyway notes, Confluence
  - Subtasks 5–7: Milestone 2 report documents (requirements elicitation, use cases/flows, changes/Jira/PR list)

## 3. Milestone 2 Pull Request List (from `git log --merges origin/dev`)
| PR | Branch | Summary |
|---|---|---|
| #54 | `milestone-2-SCRUM-136-SKN-39-Offer-entity-and-submit-offer-API` | Offer entity and submit offer API (`FR-25`, `FR-29`) |
| #55 | `milestone_2/feat-SCRUM-157-contract-from-offer` | Create draft rental contract from accepted offer (`FR-30`, `FR-31`) |
| #56 | `milestone_2/feat-SKN-54-login-rate-limit-cors` | Login rate limiting and CORS hardening |
| #57 | `milestone_2/feat-SCRUM-185-ticket-submit-api` | Maintenance ticket submission API (`FR-35`) |
| #58 | `milestone_2/feat-SCRUM-206-admin-create-staff-accounts` | Admin creation of maintenance staff accounts (`FR-07`) |
| #60 | `milestone_2/feat-SCRUM-211-lead-capture-whatsapp` | WhatsApp lead capture endpoint (`FR-39`) |
| #62 | `milestone_2/feat-SKN-53-leads-inbox-status` | Leads inbox & status update (`SKN-53` / `SCRUM-217`, `FR-40`) |
| #64 | `milestone_2/feat-SKN-58-localised-api-data` | Localised API data (`SKN-58` / `SCRUM-240`, `NFR-07`) |
| Pending | `milestone_2/feat-SKN-59-property-detail-page` | Property detail page & M2 report (`SKN-59` / `SCRUM-244`) |
