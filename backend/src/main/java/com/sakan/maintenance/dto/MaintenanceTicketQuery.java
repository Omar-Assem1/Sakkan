package com.sakan.maintenance.dto;

import org.springframework.data.domain.Sort;

import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;

public record MaintenanceTicketQuery(
        Long propertyId,
        TicketStatus status,
        TicketPriority priority,
        TicketCategory category,
        MaintenanceTicketSortBy sortBy,
        Sort.Direction sortDir,
        int page,
        int size) {
}
