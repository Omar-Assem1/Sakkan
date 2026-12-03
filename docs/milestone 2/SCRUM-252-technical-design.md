# SCRUM-252 — SCRUM-252 Technical Design

## Goal

Keep listing availability in sync with completed sale offers and activated rental contracts (FR-18).

## Existing shared mechanism

`StatusTransitionService` validates an allowed transition, applies it, and publishes `StatusChangedEvent` in the same application transaction. Offer decisions already use this service. `PropertyStatus` permits `PUBLISHED → SOLD` and `PUBLISHED → RENTED`; the status rules are defined in the enum.

## Propagation listener

`PropertyStatusPropagationListener` consumes only the event combinations that affect listings:

| Event | Lookup | Condition | Listing target |
|---|---|---|---|
| `Offer` → `ACCEPTED` | Offer, then its property | Property purpose is `SALE` | `SOLD` |
| `Contract` → `ACTIVE` | Contract, then its property | Any rental contract activation | `RENTED` |

The listener locks the property row with `findByIdForUpdate`, applies the shared property transition rules, and saves the property. Repeated delivery is idempotent when the property already has the target status. Accepted rental offers do not mark a listing rented; contract activation is the rental lifecycle boundary.

## Offer creation guard

`OfferService.createOffer` already permits offers only while the property is `PUBLISHED`. The regression test covers both terminal availability states, `RENTED` and `SOLD`, and verifies that no offer is saved.

## API and persistence impact

This change adds no endpoint or stored field. Swagger/OpenAPI stays unchanged. No Flyway migration is needed. The event flow is internal to the application.

## Dependency to close

SCRUM-164 (SKN-44) remains in progress. Its activation transition must publish `StatusChangedEvent` with `entityType = "Contract"`, the contract ID, and `newStatus = "ACTIVE"`. The listener path and unit test are ready for that event; verify the integration after SCRUM-164 is merged.
