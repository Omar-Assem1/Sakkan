# SCRUM-252 — Listing Status Request Flow

## Sale flow

1. A buyer submits an offer for a `PUBLISHED` listing.
2. The listing owner or assigned agent accepts the offer.
3. OfferService transitions the offer to `ACCEPTED` through `StatusTransitionService`.
4. The service publishes a `StatusChangedEvent` for the offer.
5. `PropertyStatusPropagationListener` loads the offer and locks its property row.
6. If the property purpose is `SALE`, the listener transitions it from `PUBLISHED` to `SOLD`.
7. Future offer creation fails because OfferService accepts new offers only for `PUBLISHED` properties.

## Rental flow

1. A buyer/tenant submits an offer for a `PUBLISHED` rental listing.
2. The owner or assigned agent accepts the offer. This alone does not mark the listing rented.
3. An owner or agent creates a draft contract from the accepted offer.
4. Contract activation transitions the contract to `ACTIVE` and must publish a `Contract` status event.
5. `PropertyStatusPropagationListener` loads the contract, locks its property row, and transitions the listing to `RENTED`.
6. Future offer creation fails because the listing is no longer `PUBLISHED`.

## Failure and consistency behavior

The listener runs synchronously in the event transaction. Missing related records fail the operation rather than silently leaving the listing inconsistent. A repeated event for a property already in the target state is a no-op. A property row lock serializes simultaneous status changes.

## Integration verification

SCRUM-164 is merged. Its activation transition publishes the shared Contract → ACTIVE event, and `ContractActivationIntegrationTest` verifies that the listing is persisted as RENTED after successful activation.
