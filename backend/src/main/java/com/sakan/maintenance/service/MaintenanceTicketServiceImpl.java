package com.sakan.maintenance.service;

import java.time.Clock;

import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;

// Micro-Slice 1a unannotated stub: @Service/@Transactional are added in Micro-Slice 1c once
// MaintenanceTicketRepository and ContractServiceActiveLeaseLookup exist as Spring beans.
public class MaintenanceTicketServiceImpl implements MaintenanceTicketService {

    private final MaintenanceTicketRepository ticketRepository;
    private final ActiveLeaseLookup activeLeaseLookup;
    private final StatusTransitionService statusTransitionService;
    private final Clock clock;

    public MaintenanceTicketServiceImpl(
            MaintenanceTicketRepository ticketRepository,
            ActiveLeaseLookup activeLeaseLookup,
            StatusTransitionService statusTransitionService,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.activeLeaseLookup = activeLeaseLookup;
        this.statusTransitionService = statusTransitionService;
        this.clock = clock;
    }

    @Override
    public MaintenanceTicketResponse submitTicket(CreateMaintenanceTicketRequest request, AuthenticatedUser actor) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 1c");
    }
}
