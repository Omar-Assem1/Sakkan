# Milestone 2 — Use Case Diagrams and Flows of Events

PlantUML source: [m2-core-use-cases.puml](./diagrams/m2-core-use-cases.puml)

## 1. Make Offer (`FR-25`, `FR-29`)
- **Primary Actor:** `BUYER_TENANT`
- **Preconditions:** Authenticated as `BUYER_TENANT`; target property exists and has status `PUBLISHED`.
- **Main Flow:**
  1. Buyer opens the property detail page and clicks **Make Offer**.
  2. Buyer enters `amount`, `currency`, and optional `message`, and submits (`POST /api/offers`).
  3. System validates fields, verifies the property is `PUBLISHED`, and checks no active (`PENDING`/`COUNTERED`) offer exists for `(buyerId, propertyId)`.
  4. System persists the offer with status `PENDING` and default 7-day expiry, and returns `201 Created` with localised `locationName` and `amenityNames`.
- **Alternative / Exception Flows:**
  - `403 Forbidden`: Caller is not `BUYER_TENANT` (e.g., `OWNER`, `AGENT`, `ADMIN`).
  - `404 Not Found`: Property does not exist.
  - `409 Conflict`: Property is not `PUBLISHED` or buyer already has an active offer on the listing.

## 2. Create Contract (`FR-30`, `FR-31`)
- **Primary Actor:** `OWNER` or assigned `AGENT`
- **Preconditions:** Authenticated as `OWNER` or `AGENT` managing the listing; referenced offer has status `ACCEPTED` and has no existing contract.
- **Main Flow:**
  1. Owner/Agent submits `offerId`, `startDate`, and `endDate` (`POST /api/contracts`).
  2. System validates `startDate >= today` and `endDate > startDate`.
  3. System verifies offer exists, caller is owner or assigned agent of the offer's property, offer status is `ACCEPTED`, and no contract exists for `offerId`.
  4. System persists a `DRAFT` contract with `monthlyRent` and `currency` from the offer and returns `201 Created` with localised property names.
- **Alternative / Exception Flows:**
  - `400 Bad Request`: Invalid date range or missing fields.
  - `403 Forbidden`: Caller does not own or manage the property.
  - `409 Conflict`: Offer is not `ACCEPTED` or already has a contract.

## 3. Record Payment (`FR-32`, `FR-33`, `FR-34`)
- **Primary Actor:** `OWNER` or `AGENT` (recording/verifying simulated rent payment)
- **Preconditions:** Contract is `ACTIVE` with generated monthly payment records (`PENDING` or `OVERDUE`).
- **Main Flow:**
  1. Owner/Agent views the contract's payment schedule (`FR-34`) and selects a `PENDING` or `OVERDUE` installment.
  2. Owner/Agent records the simulated payment with payment timestamp/reference.
  3. System transitions the payment status to `PAID` and updates payment history.
- **Alternative / Exception Flows:**
  - Payment already `PAID` -> rejected as invalid transition (`409 Conflict`).
  - Unauthorised caller -> `403 Forbidden`.

## 4. Submit Ticket (`FR-35`, `FR-37`)
- **Primary Actor:** `BUYER_TENANT`
- **Preconditions:** Authenticated as `BUYER_TENANT`; caller has an `ACTIVE` rental contract on `propertyId`.
- **Main Flow:**
  1. Tenant submits `propertyId`, `title`, `description`, `category`, `priority`, and optional `preferredVisitTime` (`POST /api/maintenance/tickets`).
  2. System verifies an `ACTIVE` contract exists for `(tenantId, propertyId)` via `ContractService.findActiveContract`.
  3. System persists the ticket with status `OPEN` and returns `201 Created`.
- **Alternative / Exception Flows:**
  - `403 Forbidden`: Caller is not `BUYER_TENANT` or has no `ACTIVE` contract on the property.
  - `400 Bad Request`: Missing or invalid ticket fields.

## 5. Contact via WhatsApp (`FR-39`, `FR-40`)
- **Primary Actor:** Visitor or authenticated user
- **Preconditions:** Target property is `PUBLISHED`; assigned agent or owner has a valid E.164 phone number.
- **Main Flow:**
  1. User clicks **Contact via WhatsApp** on the property detail page (`POST /api/leads`).
  2. System resolves the contact phone (assigned agent's phone if valid E.164, otherwise owner's phone).
  3. System persists a `Lead` with `channel = WHATSAPP`, `status = NEW`, and `interestedUserId` (nullable for anonymous visitors).
  4. System builds `https://wa.me/<phone>?text=...` prefilled with the listing title and returns `201 Created` with `leadId` and `whatsappUrl`.
  5. Frontend redirects the user to `whatsappUrl`; listing owner/agent can manage the lead in `/leads` (`NEW -> CONTACTED -> CLOSED`).
- **Alternative / Exception Flows:**
  - `404 Not Found`: Property missing or not `PUBLISHED`.
  - `409 Conflict`: Neither agent nor owner has a valid E.164 phone number.
