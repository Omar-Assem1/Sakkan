package com.sakan.maintenance.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.MaintenanceTicketHistory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.domain.TicketStatusTransitions;
import com.sakan.maintenance.dto.AssignMaintenanceTicketRequest;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceStaffOptionResponse;
import com.sakan.maintenance.dto.MaintenanceTicketHistoryResponse;
import com.sakan.maintenance.dto.MaintenanceTicketQuery;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.dto.MaintenanceTicketSortBy;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;
import com.sakan.maintenance.service.MaintenanceStaffLookup.StaffCandidate;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;

@Service
@Transactional
public class MaintenanceTicketServiceImpl implements MaintenanceTicketService {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceTicketServiceImpl.class);
    private static final String ENTITY_TYPE = "MaintenanceTicket";
    private static final String MAINTENANCE_STAFF_ROLE = "MAINTENANCE_STAFF";
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final MaintenanceTicketRepository ticketRepository;
    private final MaintenanceTicketHistoryRepository historyRepository;
    private final ActiveLeaseLookup activeLeaseLookup;
    private final PropertyOwnershipLookup propertyOwnershipLookup;
    private final MaintenanceStaffLookup maintenanceStaffLookup;
    private final StatusTransitionService statusTransitionService;
    private final Clock clock;

    public MaintenanceTicketServiceImpl(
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
    @Transactional(readOnly = true)
    public PageResponse<MaintenanceTicketResponse> listTickets(
            MaintenanceTicketQuery query, AuthenticatedUser actor) {
        if (query.propertyId() != null && query.propertyId() < 1) {
            throw new IllegalArgumentException("propertyId must be a positive integer");
        }

        int page = Math.max(query.page(), 0);
        int size = clampPageSize(query.size());
        MaintenanceTicketSortBy sortBy = query.sortBy() == null ? MaintenanceTicketSortBy.CREATED_AT : query.sortBy();
        Sort.Direction sortDir = query.sortDir() == null ? Sort.Direction.DESC : query.sortDir();

        boolean isAdmin = actor.hasRole(AuthenticatedUser.ADMIN);
        List<Specification<MaintenanceTicket>> roleScopes = new ArrayList<>();

        if (!isAdmin) {
            boolean hasRecognizedRole = false;
            Long filterPropertyId = query.propertyId();

            // Evaluate every held role independently and union authorized scopes via OR so multi-role users
            // retain visibility across all of their roles without widening per-property access on unauthorized roles.
            if (actor.canManageListings()) {
                hasRecognizedRole = true;
                if (filterPropertyId != null) {
                    if (canManageProperty(filterPropertyId, actor.id())) {
                        roleScopes.add((root, cq, cb) -> cb.equal(root.get("propertyId"), filterPropertyId));
                    }
                } else {
                    List<Long> managedIds = propertyOwnershipLookup.findManagedPropertyIds(actor.id());
                    if (!managedIds.isEmpty()) {
                        roleScopes.add((root, cq, cb) -> root.get("propertyId").in(managedIds));
                    }
                }
            }

            if (actor.hasRole(MAINTENANCE_STAFF_ROLE)) {
                hasRecognizedRole = true;
                if (filterPropertyId == null
                        || ticketRepository.existsByAssignedStaffIdAndPropertyId(actor.id(), filterPropertyId)) {
                    Long staffId = actor.id();
                    roleScopes.add((root, cq, cb) -> cb.equal(root.get("assignedStaffId"), staffId));
                }
            }

            if (actor.hasRole(AuthenticatedUser.BUYER_TENANT)) {
                hasRecognizedRole = true;
                if (filterPropertyId == null
                        || activeLeaseLookup.findActiveContractId(actor.id(), filterPropertyId).isPresent()
                        || ticketRepository.existsByTenantIdAndPropertyId(actor.id(), filterPropertyId)) {
                    Long tenantId = actor.id();
                    roleScopes.add((root, cq, cb) -> cb.equal(root.get("tenantId"), tenantId));
                }
            }

            if (!hasRecognizedRole) {
                throw new ForbiddenOperationException("You do not have permission to list maintenance tickets");
            }

            if (filterPropertyId != null && roleScopes.isEmpty()) {
                throw new ForbiddenOperationException(
                        "You do not have access to maintenance tickets on property " + filterPropertyId);
            }

            if (filterPropertyId == null && roleScopes.isEmpty()) {
                return new PageResponse<>(List.of(), page, size, 0, 0);
            }
        }

        Specification<MaintenanceTicket> spec = (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (query.propertyId() != null) {
                predicates.add(cb.equal(root.get("propertyId"), query.propertyId()));
            }
            if (!isAdmin) {
                List<Predicate> scopePredicates = roleScopes.stream()
                        .map(scope -> scope.toPredicate(root, criteriaQuery, cb))
                        .toList();
                predicates.add(scopePredicates.size() == 1
                        ? scopePredicates.getFirst()
                        : cb.or(scopePredicates.toArray(Predicate[]::new)));
            }
            if (query.status() != null) {
                predicates.add(cb.equal(root.get("status"), query.status()));
            }
            if (query.priority() != null) {
                predicates.add(cb.equal(root.get("priority"), query.priority()));
            }
            if (query.category() != null) {
                predicates.add(cb.equal(root.get("category"), query.category()));
            }

            // Guard orderBy away from Spring Data's pagination COUNT query so Hibernate/PostgreSQL never fail on ORDER BY.
            if (criteriaQuery != null
                    && criteriaQuery.getResultType() != Long.class
                    && criteriaQuery.getResultType() != long.class) {
                if (sortBy == MaintenanceTicketSortBy.PRIORITY) {
                    Expression<Integer> severityRank = cb.<Integer>selectCase()
                            .when(cb.equal(root.get("priority"), TicketPriority.URGENT), 4)
                            .when(cb.equal(root.get("priority"), TicketPriority.HIGH), 3)
                            .when(cb.equal(root.get("priority"), TicketPriority.MEDIUM), 2)
                            .when(cb.equal(root.get("priority"), TicketPriority.LOW), 1)
                            .otherwise(0);
                    Order primary = sortDir == Sort.Direction.ASC ? cb.asc(severityRank) : cb.desc(severityRank);
                    criteriaQuery.orderBy(primary, cb.desc(root.get("createdAt")), cb.desc(root.get("id")));
                } else {
                    Order primary = sortDir == Sort.Direction.ASC
                            ? cb.asc(root.get("createdAt"))
                            : cb.desc(root.get("createdAt"));
                    criteriaQuery.orderBy(primary, cb.desc(root.get("id")));
                }
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<MaintenanceTicket> result = ticketRepository.findAll(spec, PageRequest.of(page, size));
        return PageResponse.from(result.map(MaintenanceTicketServiceImpl::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public MaintenanceTicketResponse getTicketById(Long ticketId, AuthenticatedUser actor) {
        MaintenanceTicket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance ticket " + ticketId + " not found"));
        requireCanView(ticket, actor);
        return toResponse(ticket);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MaintenanceTicketHistoryResponse> getTicketHistory(Long ticketId, AuthenticatedUser actor) {
        MaintenanceTicket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance ticket " + ticketId + " not found"));
        requireCanView(ticket, actor);
        return historyRepository.findByTicketIdOrderByOccurredAtDescIdDesc(ticketId).stream()
                .map(MaintenanceTicketServiceImpl::toHistoryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MaintenanceStaffOptionResponse> listAvailableStaff() {
        return maintenanceStaffLookup.findEnabledMaintenanceStaff().stream()
                .map(option -> new MaintenanceStaffOptionResponse(option.id(), option.username()))
                .toList();
    }

    private void requireCanView(MaintenanceTicket ticket, AuthenticatedUser actor) {
        if (actor.hasRole(AuthenticatedUser.ADMIN)) {
            return;
        }
        if (actor.canManageListings() && isPropertyManager(ticket.getPropertyId(), actor.id())) {
            return;
        }
        if (actor.hasRole(MAINTENANCE_STAFF_ROLE) && actor.id().equals(ticket.getAssignedStaffId())) {
            return;
        }
        if (actor.hasRole(AuthenticatedUser.BUYER_TENANT) && actor.id().equals(ticket.getTenantId())) {
            return;
        }
        throw new ForbiddenOperationException("You do not have permission to view this maintenance ticket");
    }

    private boolean isPropertyManager(Long propertyId, Long userId) {
        return propertyOwnershipLookup.findOwnership(propertyId)
                .map(parties -> parties.isOwnerOrAgent(userId))
                .orElse(false);
    }

    private boolean canManageProperty(Long propertyId, Long userId) {
        return isPropertyManager(propertyId, userId)
                || propertyOwnershipLookup.findManagedPropertyIds(userId).contains(propertyId);
    }

    private static int clampPageSize(int size) {
        if (size < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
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

    private static MaintenanceTicketHistoryResponse toHistoryResponse(MaintenanceTicketHistory entry) {
        return new MaintenanceTicketHistoryResponse(
                entry.getId(),
                entry.getTicketId(),
                entry.getPreviousStatus(),
                entry.getNewStatus(),
                entry.getAssignedStaffId(),
                entry.getChangedBy(),
                entry.getOccurredAt());
    }
}
