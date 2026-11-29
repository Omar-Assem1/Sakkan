package com.sakan.contract.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** API response representing a rental contract (FR-30, FR-31). */
public record ContractResponse(
        @Schema(description = "Contract ID", example = "1") Long id,
        @Schema(description = "Accepted offer ID", example = "100") Long offerId,
        @Schema(description = "Property ID", example = "50") Long propertyId,
        @Schema(description = "Owner/lessor user ID", example = "10") Long ownerId,
        @Schema(description = "Tenant/lessee user ID", example = "20") Long tenantId,
        @Schema(description = "Contract start date", example = "2026-12-01") LocalDate startDate,
        @Schema(description = "Contract end date", example = "2027-12-01") LocalDate endDate,
        @Schema(description = "Agreed monthly rent", example = "15000.00") BigDecimal monthlyRent,
        @Schema(description = "Currency code (EGP or USD)", example = "EGP") String currency,
        @Schema(description = "Current lifecycle status", example = "DRAFT") ContractStatus status,
        @Schema(description = "Creation timestamp") Instant createdAt,
        @Schema(description = "Last update timestamp") Instant updatedAt) {

    public static ContractResponse from(Contract contract) {
        return new ContractResponse(
                contract.getId(),
                contract.getOfferId(),
                contract.getPropertyId(),
                contract.getOwnerId(),
                contract.getTenantId(),
                contract.getStartDate(),
                contract.getEndDate(),
                contract.getMonthlyRent(),
                contract.getCurrency() != null ? contract.getCurrency().name() : null,
                contract.getStatus(),
                contract.getCreatedAt(),
                contract.getUpdatedAt());
    }
}
