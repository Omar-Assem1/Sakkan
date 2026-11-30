package com.sakan.offer.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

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
        Instant updatedAt,
        String locationName,
        List<String> amenityNames) {

    public OfferResponse(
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
        this(id, propertyId, buyerId, amount, currency, message, status, expiresAt, createdAt, updatedAt,
                null, List.of());
    }
}
