package com.sakan.maintenance.service;

import com.sakan.common.event.StatusChangedEvent;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;

// Micro-Slice 3a unannotated stub: @Component/@EventListener are added in Micro-Slice 3b so existing
// SCRUM-185/190 ITs do not trigger UnsupportedOperationException during status publication in 3a.
public class MaintenanceTicketHistoryListener {

    private final MaintenanceTicketHistoryRepository historyRepository;
    private final MaintenanceTicketRepository ticketRepository;

    public MaintenanceTicketHistoryListener(
            MaintenanceTicketHistoryRepository historyRepository,
            MaintenanceTicketRepository ticketRepository) {
        this.historyRepository = historyRepository;
        this.ticketRepository = ticketRepository;
    }

    public void onStatusChanged(StatusChangedEvent event) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 3b");
    }
}
