package com.sakan.contract.service;

import java.math.BigDecimal;

/**
 * Snapshot of an offer's fields needed by the contract module (FR-30, FR-31).
 *
 * <p>// TODO(SCRUM-136): replace with merged OfferService DTO once the offer module is merged.
 */
public record OfferSnapshot(
        Long offerId,
        Long propertyId,
        Long tenantId,
        BigDecimal amount,
        String currency,
        String status) {
}
