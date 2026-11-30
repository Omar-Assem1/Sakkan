package com.sakan.maintenance.service;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.dto.AssignMaintenanceTicketRequest;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;

@Service
@Transactional
public class MaintenanceTicketServiceImpl implements MaintenanceTicketService {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceTicketServiceImpl.class);
    private static final String ENTITY_TYPE = "MaintenanceTicket";

    private final MaintenanceTicketRepository ticketRepository;
    private final ActiveLeaseLookup activeLeaseLookup;
    private final PropertyOwnershipLookup propertyOwnershipLookup;
    private final MaintenanceStaffLookup maintenanceStaffLookup;
    private final StatusTransitionService statusTransitionService;
    private final Clock clock;

    public MaintenanceTicketServiceImpl(
            MaintenanceTicketRepository ticketRepository,
            ActiveLeaseLookup activeLeaseLookup,
            PropertyOwnershipLookup propertyOwnershipLookup,
            MaintenanceStaffLookup maintenanceStaffLookup,
            StatusTransitionService statusTransitionService,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.activeLeaseLookup = activeLeaseLookup;
        this.propertyOwnershipLookup = propertyOwnershipLookup;
        this.maintenanceStaffLookup = maintenanceStaffLookup;
        this.statusTransitionService = statusTransitionService;
        this.clock = clock;
    }

    @Override
    public MaintenanceTicketResponse submitTicket(CreateMaintenanceTicketRequest request, AuthenticatedUser actor) {
        // Uniform 403 whether the property does not exist or lacks an ACTIVE lease to prevent ID enumeration.
        Long contractId = activeLeaseLookup.findActiveContractId(actor.id(), request.propertyId())
                .orElseThrow(() -> new ForbiddenOperationException(
                        "An active rental contract on this property is required to submit a maintenance ticket"));

        Instant now = Instant.now(clock);
        MaintenanceTicket ticket = MaintenanceTicket.open(
                request.propertyId(),
                contractId,
                actor.id(),
                request.category(),
                request.priority(),
                request.title(),
                request.description(),
                request.preferredVisitTime(),
                now);

        MaintenanceTicket saved = ticketRepository.save(ticket);

        statusTransitionService.publishInitialStatus(
                ENTITY_TYPE, saved.getId(), TicketStatus.OPEN, "user:" + actor.id());

        log.info("Maintenance ticket {} opened on property {} (contract {}) by user {}",
                saved.getId(), saved.getPropertyId(), saved.getContractId(), actor.id());

        return toResponse(saved);
    }

    @Override
    public MaintenanceTicketResponse assignTicket(
            Long ticketId, AssignMaintenanceTicketRequest request, AuthenticatedUser actor) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 2c");
    }

    @Override
    public MaintenanceTicketResponse startTicket(Long ticketId, AuthenticatedUser actor) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 2c");
    }

    @Override
    public MaintenanceTicketResponse resolveTicket(Long ticketId, AuthenticatedUser actor) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 2c");
    }

    private static MaintenanceTicketResponse toResponse(MaintenanceTicket ticket) {
        return new MaintenanceTicketResponse(
                ticket.getId(),
                ticket.getPropertyId(),
                ticket.getContractId(),
                ticket.getTenantId(),
                ticket.getAssignedStaffId(),
                ticket.getCategory(),
                ticket.getPriority(),
                ticket.getStatus(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getPreferredVisitTime(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt());
    }
}
