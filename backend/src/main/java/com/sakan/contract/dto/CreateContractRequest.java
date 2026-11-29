package com.sakan.contract.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Request body for {@code POST /api/contracts} (Form 11, FR-30, FR-31). */
public record CreateContractRequest(
        @Schema(description = "ID of the accepted offer to convert into a contract", example = "100")
        @NotNull(message = "offerId is required")
        Long offerId,

        @Schema(description = "Contract start date (today or in the future)", example = "2026-12-01")
        @NotNull(message = "startDate is required")
        LocalDate startDate,

        @Schema(description = "Contract end date (must be after startDate)", example = "2027-12-01")
        @NotNull(message = "endDate is required")
        LocalDate endDate) {
}
