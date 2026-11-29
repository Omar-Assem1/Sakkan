package com.sakan.offer.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.sakan.common.domain.Currency;
import com.sakan.offer.domain.OfferStatus;

public record OfferResponse(
        Long id,
        Long propertyId,
        Long buyerId,
        BigDecimal amount,
        Currency currency,
        String message,
        OfferStatus status,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt) {
}
