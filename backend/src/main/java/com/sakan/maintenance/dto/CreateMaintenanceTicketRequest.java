package com.sakan.maintenance.dto;

import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateMaintenanceTicketRequest(
        @Schema(description = "ID of the leased property", example = "50")
        @NotNull
        @Positive
        Long propertyId,

        @Schema(description = "Issue category", example = "PLUMBING")
        @NotNull
        TicketCategory category,

        @Schema(description = "Urgency priority", example = "HIGH")
        @NotNull
        TicketPriority priority,

        @Schema(description = "Short issue summary", example = "Leaking kitchen sink pipe")
        @NotBlank
        @Size(max = 150)
        String title,

        @Schema(description = "Detailed issue description", example = "Water drips continuously from the trap under the kitchen sink.")
        @NotBlank
        @Size(max = 2000)
        String description,

        @Schema(description = "Optional tenant preferred visit window", example = "Weekdays 18:00-20:00", nullable = true)
        @Size(max = 200)
        String preferredVisitTime) {
}
