# SKN-40: Accept, reject, and counter offers

## Offer lifecycle

| Current status | Allowed next status |
| --- | --- |
| `PENDING` | `COUNTERED`, `ACCEPTED`, `REJECTED`, `EXPIRED` |
| `COUNTERED` | `ACCEPTED`, `REJECTED`, `EXPIRED` |
| `ACCEPTED`, `REJECTED`, `EXPIRED` | None (terminal) |

All interactive status changes pass through the shared `StatusTransitionService`, which rejects invalid transitions and publishes a `StatusChangedEvent` for the offer.

## Responding parties

- The property owner or assigned agent can counter, accept, or reject a `PENDING` offer.
- Only the original buyer can accept or reject a `COUNTERED` offer.
- An offer that has expired is moved to `EXPIRED` when a party attempts to respond; no response is applied.
- The API also enforces roles: `OWNER`/`AGENT` for counters and `BUYER_TENANT`/`OWNER`/`AGENT` for accept/reject. The service checks the specific property or buyer relationship.

## API

- `PATCH /api/offers/{id}/counter` — JSON body has `amount`, `currency`, optional `message`, and optional future `expiresAt`.
- `PATCH /api/offers/{id}/accept` — no body.
- `PATCH /api/offers/{id}/reject` — no body.
- `GET /api/offers/my` — returns the authenticated user's sent and received offers, including current negotiation status.

OpenAPI operation descriptions and response codes are declared on `OfferController` and served by springdoc.

## Flyway

No migration is required for SKN-40. The existing `offer.status` column and `PENDING`, `COUNTERED`, `ACCEPTED`, `REJECTED`, and `EXPIRED` values already support this negotiation lifecycle.
