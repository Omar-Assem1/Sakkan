package com.sakan.maintenance.service;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.sakan.common.event.StatusChangedEvent;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.MaintenanceTicketHistory;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;

@Component
public class MaintenanceTicketHistoryListener {

    private static final String ENTITY_TYPE = "MaintenanceTicket";

    private final MaintenanceTicketHistoryRepository historyRepository;
    private final MaintenanceTicketRepository ticketRepository;

    public MaintenanceTicketHistoryListener(
            MaintenanceTicketHistoryRepository historyRepository,
            MaintenanceTicketRepository ticketRepository) {
        this.historyRepository = historyRepository;
        this.ticketRepository = ticketRepository;
    }

    // Synchronous @EventListener participates in the caller's @Transactional boundary so history rolls back atomically.
    @EventListener
    public void onStatusChanged(StatusChangedEvent event) {
        if (event == null || !ENTITY_TYPE.equals(event.entityType())) {
            return;
        }

        Long ticketId = Long.valueOf(event.entityId());
        TicketStatus previousStatus = event.previousStatus() == null
                ? null
                : TicketStatus.valueOf(event.previousStatus());
        TicketStatus newStatus = TicketStatus.valueOf(event.newStatus());

        Long assignedStaffId = ticketRepository.findById(ticketId)
                .map(MaintenanceTicket::getAssignedStaffId)
                .orElse(null);

        MaintenanceTicketHistory entry = MaintenanceTicketHistory.record(
                ticketId,
                previousStatus,
                newStatus,
                assignedStaffId,
                event.actor(),
                event.occurredAt());

        historyRepository.save(entry);
    }
}
