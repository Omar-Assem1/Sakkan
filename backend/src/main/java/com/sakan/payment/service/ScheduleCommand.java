package com.sakan.payment.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import com.sakan.common.domain.Currency;

/**
 * Command payload passed into {@link PaymentScheduleService} to generate a contract's monthly
 * payment schedule without coupling {@code com.sakan.payment} to {@code com.sakan.contract}.
 */
public record ScheduleCommand(
        Long contractId,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal monthlyRent,
        Currency currency) {

    public ScheduleCommand {
        Objects.requireNonNull(contractId, "contractId must not be null");
        Objects.requireNonNull(startDate, "startDate must not be null");
        Objects.requireNonNull(endDate, "endDate must not be null");
        Objects.requireNonNull(monthlyRent, "monthlyRent must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        if (!endDate.isAfter(startDate)) {
            throw new IllegalArgumentException("endDate must be strictly after startDate");
        }
        if (monthlyRent.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("monthlyRent must be strictly positive");
        }
    }
}
