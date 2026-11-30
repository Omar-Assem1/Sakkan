# Milestone 2 — Requirements Elicitation (FR-07, FR-25 to FR-40)

Source baseline: `docs/requirements/Sakan_02_Requirements_FR_NFR.md` and Milestone 2 implementation on `dev` / `milestone_2/feat-SKN-59-property-detail-page`.

## 1. Admin Staff Account Creation (FR-07)
- **FR-07:** An admin can create Maintenance Staff accounts (`POST /api/admin/users/staff`, `SCRUM-206`, PR #58).
  - **Actors:** Admin (`ROLE_ADMIN`).
  - **Preconditions:** Caller is authenticated as `ADMIN`.
  - **Rules:** Staff accounts are created enabled with `MAINTENANCE_STAFF` role; `ADMIN` role cannot be assigned through staff creation.

## 2. Offers and Negotiation (FR-25 to FR-29)
- **FR-25:** Buyers/tenants can submit an offer (`amount`, `currency`, optional `message`, optional `expiresAt`) on a `PUBLISHED` listing (`POST /api/offers`, `SCRUM-136`, PR #54).
- **FR-26:** Owners/agents can accept, reject, or counter with a new amount; buyers can accept or reject a counter.
- **FR-27:** Offers have an expiry timestamp (default 7 days when omitted); expired offers transition automatically to `EXPIRED`.
- **FR-28:** Offer lifecycle: `PENDING -> COUNTERED -> ACCEPTED / REJECTED / EXPIRED`.
- **FR-29:** A buyer can have at most one active (`PENDING` or `COUNTERED`) offer per listing at a time (enforced via `uq_offer_active_buyer_property` and `ActiveOfferConflictException` -> `409 Conflict`).

## 3. Rental Contracts and Payments (FR-30 to FR-34)
- **FR-30:** An `ACCEPTED` offer can be converted into a `DRAFT` rental contract (`POST /api/contracts`, `SCRUM-157`, PR #55).
- **FR-31:** A contract records `startDate`, `endDate`, `monthlyRent`, `currency`, `ownerId`, and `tenantId`, enforcing one contract per offer (`uq_contract_offer_id`) and owner/assigned-agent authorization.
- **FR-32:** On contract activation, the system generates a monthly payment schedule (one record per month).
- **FR-33:** Payments have status `PENDING`, `PAID`, or `OVERDUE`, with `OVERDUE` set automatically after the due date.
- **FR-34:** Tenants and owners can view payment history with filters.

## 4. Maintenance Tickets (FR-35 to FR-38)
- **FR-35:** A `BUYER_TENANT` with an `ACTIVE` contract on the property can submit a maintenance ticket (`title`, `description`, `category`, `priority` in `LOW`/`MEDIUM`/`HIGH`/`URGENT`, optional `preferredVisitTime`) (`POST /api/maintenance/tickets`, `SCRUM-185`, PR #57).
- **FR-36:** An owner or admin assigns a ticket to a `MAINTENANCE_STAFF` member.
- **FR-37:** Ticket lifecycle: `OPEN -> ASSIGNED -> IN_PROGRESS -> RESOLVED`.
- **FR-38:** All involved parties (tenant, owner, assigned staff, admin) can view ticket history and current status.

## 5. Leads and Contact (FR-39 to FR-40)
- **FR-39:** The property detail page provides a **Contact via WhatsApp** button that records a `NEW` lead (`POST /api/leads`, `SCRUM-211`, PR #60) and opens `https://wa.me/<e164>?text=...` prefilled with the listing title, using the assigned agent's phone or falling back to the owner's phone.
- **FR-40:** Owners and assigned agents can view their paginated leads inbox (`GET /api/leads`, filtered by listing ownership and optional status) and transition lead status `NEW -> CONTACTED -> CLOSED` (`PATCH /api/leads/{id}/status`, `SCRUM-217`, PR #62).
