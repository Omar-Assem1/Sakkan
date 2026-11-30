package com.sakan.maintenance.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.BiConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.domain.TicketStatusTransitions;
import com.sakan.maintenance.dto.AssignMaintenanceTicketRequest;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketHistoryResponse;
import com.sakan.maintenance.dto.MaintenanceTicketQuery;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;
import com.sakan.maintenance.service.MaintenanceStaffLookup.StaffCandidate;

@Service
@Transactional
public class MaintenanceTicketServiceImpl implements MaintenanceTicketService {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceTicketServiceImpl.class);
    private static final String ENTITY_TYPE = "MaintenanceTicket";

    private final MaintenanceTicketRepository ticketRepository;
    private final MaintenanceTicketHistoryRepository historyRepository;
    private final ActiveLeaseLookup activeLeaseLookup;
    private final PropertyOwnershipLookup propertyOwnershipLookup;
    private final MaintenanceStaffLookup maintenanceStaffLookup;
    private final StatusTransitionService statusTransitionService;
    private final Clock clock;

    // Keeps Spring autowiring functional in 3a before MaintenanceTicketHistoryRepository becomes a JPA bean in 3b.
    @Autowired
    public MaintenanceTicketServiceImpl(
            MaintenanceTicketRepository ticketRepository,
            ActiveLeaseLookup activeLeaseLookup,
            PropertyOwnershipLookup propertyOwnershipLookup,
            MaintenanceStaffLookup maintenanceStaffLookup,
            StatusTransitionService statusTransitionService,
            Clock clock) {
        this(
                ticketRepository,
                null,
                activeLeaseLookup,
                propertyOwnershipLookup,
                maintenanceStaffLookup,
                statusTransitionService,
                clock);
    }

    MaintenanceTicketServiceImpl(
            MaintenanceTicketRepository ticketRepository,
            MaintenanceTicketHistoryRepository historyRepository,
            ActiveLeaseLookup activeLeaseLookup,
            PropertyOwnershipLookup propertyOwnershipLookup,
            MaintenanceStaffLookup maintenanceStaffLookup,
            StatusTransitionService statusTransitionService,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.historyRepository = historyRepository;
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
        MaintenanceTicket ticket = ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance ticket " + ticketId + " not found"));

        // Enforce ownership before status or staff checks to avoid leaking ticket state to unauthorized callers.
        if (!actor.hasRole(AuthenticatedUser.ADMIN)) {
            boolean allowed = propertyOwnershipLookup.findOwnership(ticket.getPropertyId())
                    .map(parties -> parties.isOwnerOrAgent(actor.id()))
                    .orElse(false);
            if (!allowed) {
                throw new ForbiddenOperationException(
                        "Only the property owner, assigned agent, or an admin can assign this ticket");
            }
        }

        TicketStatus previousStatus = ticket.getStatus();
        TicketStatusTransitions.rules().assertAllowed(previousStatus, TicketStatus.ASSIGNED);

        if (previousStatus == TicketStatus.ASSIGNED && request.staffId().equals(ticket.getAssignedStaffId())) {
            throw new InvalidStatusTransitionException(
                    "Maintenance ticket " + ticketId + " is already assigned to staff member " + request.staffId());
        }

        StaffCandidate staff = maintenanceStaffLookup.findById(request.staffId())
                .orElseThrow(() -> new ResourceNotFoundException("User " + request.staffId() + " not found"));
        if (!staff.enabled() || !staff.maintenanceStaff()) {
            throw new IllegalArgumentException(
                    "User " + request.staffId() + " must be an enabled MAINTENANCE_STAFF member");
        }

        Instant now = Instant.now(clock);
        statusTransitionService.transition(
                ENTITY_TYPE,
                ticket.getId(),
                previousStatus,
                TicketStatus.ASSIGNED,
                "user:" + actor.id(),
                TicketStatusTransitions.rules(),
                ignored -> ticket.assignTo(staff.id(), now));

        MaintenanceTicket saved = ticketRepository.save(ticket);
        // Flush immediately so DB constraints and same-transaction JDBC reads observe the updated status/assignee.
        ticketRepository.flush();
        log.info("Maintenance ticket {} assigned to staff {} ({} -> {}) by user {}",
                saved.getId(), saved.getAssignedStaffId(), previousStatus, TicketStatus.ASSIGNED, actor.id());

        return toResponse(saved);
    }

    @Override
    public MaintenanceTicketResponse startTicket(Long ticketId, AuthenticatedUser actor) {
        return transitionAssignedStaffTicket(ticketId, actor, TicketStatus.IN_PROGRESS, MaintenanceTicket::startWork);
    }

    @Override
    public MaintenanceTicketResponse resolveTicket(Long ticketId, AuthenticatedUser actor) {
        return transitionAssignedStaffTicket(ticketId, actor, TicketStatus.RESOLVED, MaintenanceTicket::resolve);
    }

    @Override
    public PageResponse<MaintenanceTicketResponse> listTickets(
            MaintenanceTicketQuery query, AuthenticatedUser actor) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 3c");
    }

    @Override
    public MaintenanceTicketResponse getTicketById(Long ticketId, AuthenticatedUser actor) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 3c");
    }

    @Override
    public List<MaintenanceTicketHistoryResponse> getTicketHistory(Long ticketId, AuthenticatedUser actor) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 3c");
    }

    private MaintenanceTicketResponse transitionAssignedStaffTicket(
            Long ticketId,
            AuthenticatedUser actor,
            TicketStatus targetStatus,
            BiConsumer<MaintenanceTicket, Instant> applyMutation) {
        MaintenanceTicket ticket = ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance ticket " + ticketId + " not found"));

        // Enforce assignee ownership before status validation so non-assigned staff get 403 without probing state.
        if (ticket.getAssignedStaffId() == null || !ticket.getAssignedStaffId().equals(actor.id())) {
            throw new ForbiddenOperationException(
                    "Only the assigned maintenance staff member can update this ticket");
        }

        TicketStatus previousStatus = ticket.getStatus();
        Instant now = Instant.now(clock);
        statusTransitionService.transition(
                ENTITY_TYPE,
                ticket.getId(),
                previousStatus,
                targetStatus,
                "user:" + actor.id(),
                TicketStatusTransitions.rules(),
                ignored -> applyMutation.accept(ticket, now));

        MaintenanceTicket saved = ticketRepository.save(ticket);
        // Flush immediately so DB constraints and same-transaction JDBC reads observe the updated status.
        ticketRepository.flush();
        log.info("Maintenance ticket {} transitioned {} -> {} by user {}",
                saved.getId(), previousStatus, targetStatus, actor.id());

        return toResponse(saved);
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
