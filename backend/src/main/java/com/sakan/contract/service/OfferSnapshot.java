package com.sakan.contract.service;

import java.math.BigDecimal;

/**
 * Snapshot of an offer's fields needed by the contract module (FR-30, FR-31).
 */
public record OfferSnapshot(
        Long offerId,
        Long propertyId,
        Long tenantId,
        BigDecimal amount,
        String currency,
        String status) {
}
