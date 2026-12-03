package com.sakan.maintenance.dto;

import java.time.Instant;

import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;

public record MaintenanceTicketResponse(
        Long id,
        Long propertyId,
        Long contractId,
        Long tenantId,
        Long assignedStaffId,
        TicketCategory category,
        TicketPriority priority,
        TicketStatus status,
        String title,
        String description,
        String preferredVisitTime,
        Instant createdAt,
        Instant updatedAt) {
}
