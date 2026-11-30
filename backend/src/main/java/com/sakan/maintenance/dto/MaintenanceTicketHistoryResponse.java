package com.sakan.maintenance.dto;

import java.time.Instant;

import com.sakan.maintenance.domain.TicketStatus;

public record MaintenanceTicketHistoryResponse(
        Long id,
        Long ticketId,
        TicketStatus previousStatus,
        TicketStatus newStatus,
        Long assignedStaffId,
        String changedBy,
        Instant occurredAt) {
}
