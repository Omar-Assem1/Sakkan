package com.sakan.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.sakan.common.domain.Currency;
import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** API response representing a single monthly rental payment installment (FR-32, FR-33, FR-34). */
public record PaymentResponse(
        @Schema(description = "Payment ID", example = "7") Long id,
        @Schema(description = "Parent contract ID", example = "42") Long contractId,
        @Schema(description = "Billing period start date (inclusive)", example = "2026-12-01") LocalDate periodStart,
        @Schema(description = "Billing period end date (inclusive)", example = "2026-12-31") LocalDate periodEnd,
        @Schema(description = "Payment due date (UTC date)", example = "2026-12-01") LocalDate dueDate,
        @Schema(description = "Installment amount", example = "15000.00") BigDecimal amount,
        @Schema(description = "Currency code (EGP or USD)", example = "EGP") Currency currency,
        @Schema(description = "Current payment status", example = "PENDING") PaymentStatus status,
        @Schema(description = "UTC timestamp when payment was recorded, or null if unpaid") Instant paidAt) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getContractId(),
                payment.getPeriodStart(),
                payment.getPeriodEnd(),
                payment.getDueDate(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getPaidAt());
    }
}
