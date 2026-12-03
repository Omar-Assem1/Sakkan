package com.sakan.payment.dto;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import com.sakan.payment.domain.PaymentStatus;

/** Filter criteria for {@code GET /api/payments} (FR-34). */
public record PaymentHistoryFilter(
        PaymentStatus status,
        Long contractId,
        LocalDate from,
        LocalDate to) {

    public PaymentHistoryFilter {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("'from' date must not be after 'to' date");
        }
    }

    public static PaymentHistoryFilter empty() {
        return new PaymentHistoryFilter(null, null, null, null);
    }

    /** Parses and validates raw query parameters, throwing {@link IllegalArgumentException} (400) on invalid inputs. */
    public static PaymentHistoryFilter fromRaw(
            String rawStatus, Long contractId, String rawFrom, String rawTo) {
        PaymentStatus parsedStatus = parseStatus(rawStatus);
        LocalDate parsedFrom = parseIsoDate("from", rawFrom);
        LocalDate parsedTo = parseIsoDate("to", rawTo);
        return new PaymentHistoryFilter(parsedStatus, contractId, parsedFrom, parsedTo);
    }

    private static PaymentStatus parseStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return null;
        }
        try {
            return PaymentStatus.valueOf(rawStatus.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Invalid payment status '" + rawStatus + "'. Allowed values: PENDING, PAID, OVERDUE");
        }
    }

    private static LocalDate parseIsoDate(String paramName, String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(rawDate.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(
                    "Invalid ISO date for '" + paramName + "': '" + rawDate + "'. Expected YYYY-MM-DD");
        }
    }
}
