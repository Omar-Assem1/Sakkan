# SCRUM-252 — SCRUM-252 Listing Status Propagation Test Plan

## Scope

Verify that offer and contract lifecycle events update listing status consistently and that unavailable listings cannot receive new offers.

## Tests added

| Case | Expected result | Test |
|---|---|---|
| Accepted offer for a `SALE` property | Property transitions from `PUBLISHED` to `SOLD` | `PropertyStatusPropagationListenerTest.acceptedSaleOffer_marksListingSold` |
| Accepted offer for a `RENT` property | No listing status change; wait for contract activation | `PropertyStatusPropagationListenerTest.acceptedRentalOffer_doesNotMarkListingSold` |
| Contract changes to `ACTIVE` | Property transitions from `PUBLISHED` to `RENTED` | `PropertyStatusPropagationListenerTest.activatedContract_marksListingRented` |
| Rejected offer or non-active contract event | Listener ignores it | `irrelevantTransition_isIgnored`, `contractDraftEvent_isIgnored` |
| Duplicate accepted-sale event | Already `SOLD` property is left unchanged | `alreadyPropagatedStatus_isIdempotent` |
| New offer targets a `RENTED` or `SOLD` property | Request is rejected before an offer is persisted | `OfferServiceTest.createOffer_rejectsRentedOrSoldListing` |

## Verification

Focused command:

```bash
cd backend
./mvnw -q -Dtest=PropertyStatusPropagationListenerTest,OfferServiceTest test
```

The focused backend tests pass on the SCRUM-252 branch. `ContractActivationIntegrationTest` now exercises activation through the API and verifies that the persisted listing becomes `RENTED`. This uses the `Contract` → `ACTIVE` event now published by SCRUM-164.

## Regression tags

The propagation listener tests carry `@UnitTest` and `@RegressionTest`. Offer service tests already carry both tags.
