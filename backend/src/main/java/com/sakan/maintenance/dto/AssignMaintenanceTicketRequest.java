package com.sakan.maintenance.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AssignMaintenanceTicketRequest(
        @Schema(description = "ID of the enabled MAINTENANCE_STAFF user to assign", example = "42")
        @NotNull
        @Positive
        Long staffId) {
}
