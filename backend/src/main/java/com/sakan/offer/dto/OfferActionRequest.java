package com.sakan.offer.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.sakan.common.domain.Currency;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Fields supplied when a listing manager counters an offer. */
public record OfferActionRequest(
        @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @NotNull Currency currency,
        @Size(max = 1000) String message,
        @Future Instant expiresAt) {
}
