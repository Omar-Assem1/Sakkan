package com.sakan.maintenance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.event.StatusChangedEvent;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.common.statemachine.StatusTransitions;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.domain.TicketStatusTransitions;
import com.sakan.maintenance.dto.AssignMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;
import com.sakan.maintenance.service.MaintenanceStaffLookup.StaffCandidate;
import com.sakan.maintenance.service.PropertyOwnershipLookup.PropertyParties;
import com.sakan.support.tags.UnitTest;

@UnitTest
@ExtendWith(MockitoExtension.class)
class MaintenanceTicketLifecycleServiceTest {

    private static final long TICKET_ID = 900L;
    private static final long PROPERTY_ID = 100L;
    private static final long CONTRACT_ID = 500L;
    private static final long TENANT_ID = 30L;
    private static final long OWNER_ID = 10L;
    private static final long OTHER_OWNER_ID = 11L;
    private static final long AGENT_ID = 20L;
    private static final long OTHER_AGENT_ID = 21L;
    private static final long ADMIN_ID = 1L;
    private static final long STAFF_1_ID = 40L;
    private static final long STAFF_2_ID = 41L;
    private static final Instant CREATED_AT = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-01T12:30:00Z");

    private static final AuthenticatedUser OWNER =
            new AuthenticatedUser(OWNER_ID, Set.of(AuthenticatedUser.OWNER));
    private static final AuthenticatedUser OTHER_OWNER =
            new AuthenticatedUser(OTHER_OWNER_ID, Set.of(AuthenticatedUser.OWNER));
    private static final AuthenticatedUser AGENT =
            new AuthenticatedUser(AGENT_ID, Set.of(AuthenticatedUser.AGENT));
    private static final AuthenticatedUser OTHER_AGENT =
            new AuthenticatedUser(OTHER_AGENT_ID, Set.of(AuthenticatedUser.AGENT));
    private static final AuthenticatedUser ADMIN =
            new AuthenticatedUser(ADMIN_ID, Set.of(AuthenticatedUser.ADMIN));
    private static final AuthenticatedUser STAFF_1 =
            new AuthenticatedUser(STAFF_1_ID, Set.of("MAINTENANCE_STAFF"));
    private static final AuthenticatedUser STAFF_2 =
            new AuthenticatedUser(STAFF_2_ID, Set.of("MAINTENANCE_STAFF"));

    @Mock
    private MaintenanceTicketRepository ticketRepository;

    @Mock
    private MaintenanceTicketHistoryRepository historyRepository;

    @Mock
    private ActiveLeaseLookup activeLeaseLookup;

    @Mock
    private PropertyOwnershipLookup propertyOwnershipLookup;

    @Mock
    private MaintenanceStaffLookup maintenanceStaffLookup;

    private List<StatusChangedEvent> publishedEvents;
    private StatusTransitionService statusTransitionService;
    private MaintenanceTicketService service;

    @BeforeEach
    void setUp() {
        publishedEvents = new ArrayList<>();
        statusTransitionService = spy(new StatusTransitionService(event -> {
            if (event instanceof StatusChangedEvent statusEvent) {
                publishedEvents.add(statusEvent);
            }
        }));
        service = new MaintenanceTicketServiceImpl(
                ticketRepository,
                historyRepository,
                activeLeaseLookup,
                propertyOwnershipLookup,
                maintenanceStaffLookup,
                statusTransitionService,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    static Stream<Arguments> allStatusTransitionPairs() {
        Set<List<TicketStatus>> allowed = Set.of(
                List.of(TicketStatus.OPEN, TicketStatus.ASSIGNED),
                List.of(TicketStatus.ASSIGNED, TicketStatus.ASSIGNED),
                List.of(TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS),
                List.of(TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED));
        List<Arguments> cases = new ArrayList<>();
        for (TicketStatus from : TicketStatus.values()) {
            for (TicketStatus to : TicketStatus.values()) {
                cases.add(Arguments.of(from, to, allowed.contains(List.of(from, to))));
            }
        }
        return cases.stream();
    }

    @ParameterizedTest(name = "{0} -> {1} allowed={2}")
    @MethodSource("allStatusTransitionPairs")
    @DisplayName("TicketStatusTransitions.rules enforces the full 4x4 ticket transition matrix")
    void statusTransitions_fullMatrix(TicketStatus from, TicketStatus to, boolean expectedAllowed) {
        StatusTransitions<TicketStatus> rules = TicketStatusTransitions.rules();

        assertThat(rules.isAllowed(from, to)).isEqualTo(expectedAllowed);
        if (expectedAllowed) {
            assertThatCode(() -> rules.assertAllowed(from, to)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> rules.assertAllowed(from, to))
                    .isInstanceOf(InvalidStatusTransitionException.class);
        }
    }

    @Test
    @DisplayName("assignTicket allows property OWNER to assign an OPEN ticket to enabled MAINTENANCE_STAFF")
    void assignTicket_byOwner_assignsOpenTicketAndPublishesEvent() {
        MaintenanceTicket ticket = ticket(TicketStatus.OPEN, null);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));
        when(maintenanceStaffLookup.findById(STAFF_1_ID))
                .thenReturn(Optional.of(new StaffCandidate(STAFF_1_ID, true, true)));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceTicketResponse response =
                service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), OWNER);

        verify(ticketRepository).findByIdForUpdate(TICKET_ID);
        verify(ticketRepository).save(ticket);
        verify(statusTransitionService).transition(
                eq("MaintenanceTicket"),
                eq(TICKET_ID),
                eq(TicketStatus.OPEN),
                eq(TicketStatus.ASSIGNED),
                eq("user:" + OWNER_ID),
                any(),
                any());

        assertThat(response.status()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(response.assignedStaffId()).isEqualTo(STAFF_1_ID);
        assertThat(response.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst().previousStatus()).isEqualTo("OPEN");
        assertThat(publishedEvents.getFirst().newStatus()).isEqualTo("ASSIGNED");
        assertThat(publishedEvents.getFirst().actor()).isEqualTo("user:" + OWNER_ID);
    }

    @Test
    @DisplayName("assignTicket allows assigned AGENT to assign an OPEN ticket to enabled MAINTENANCE_STAFF")
    void assignTicket_byAssignedAgent_assignsOpenTicket() {
        MaintenanceTicket ticket = ticket(TicketStatus.OPEN, null);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));
        when(maintenanceStaffLookup.findById(STAFF_1_ID))
                .thenReturn(Optional.of(new StaffCandidate(STAFF_1_ID, true, true)));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceTicketResponse response =
                service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), AGENT);

        verify(ticketRepository).findByIdForUpdate(TICKET_ID);
        verify(ticketRepository).save(ticket);
        assertThat(response.status()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(response.assignedStaffId()).isEqualTo(STAFF_1_ID);
        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst().actor()).isEqualTo("user:" + AGENT_ID);
    }

    @Test
    @DisplayName("assignTicket allows ADMIN to assign an OPEN ticket without checking property ownership")
    void assignTicket_byAdmin_bypassesOwnershipLookup() {
        MaintenanceTicket ticket = ticket(TicketStatus.OPEN, null);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(maintenanceStaffLookup.findById(STAFF_1_ID))
                .thenReturn(Optional.of(new StaffCandidate(STAFF_1_ID, true, true)));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceTicketResponse response =
                service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), ADMIN);

        verify(ticketRepository).findByIdForUpdate(TICKET_ID);
        verifyNoInteractions(propertyOwnershipLookup);
        verify(ticketRepository).save(ticket);
        assertThat(response.status()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(response.assignedStaffId()).isEqualTo(STAFF_1_ID);
        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst().actor()).isEqualTo("user:" + ADMIN_ID);
    }

    @Test
    @DisplayName("assignTicket allows reassigning an ASSIGNED ticket to a different enabled MAINTENANCE_STAFF")
    void assignTicket_reassignmentToDifferentStaff_succeeds() {
        MaintenanceTicket ticket = ticket(TicketStatus.ASSIGNED, STAFF_1_ID);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));
        when(maintenanceStaffLookup.findById(STAFF_2_ID))
                .thenReturn(Optional.of(new StaffCandidate(STAFF_2_ID, true, true)));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceTicketResponse response =
                service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_2_ID), OWNER);

        verify(ticketRepository).findByIdForUpdate(TICKET_ID);
        verify(ticketRepository).save(ticket);
        verify(statusTransitionService).transition(
                eq("MaintenanceTicket"),
                eq(TICKET_ID),
                eq(TicketStatus.ASSIGNED),
                eq(TicketStatus.ASSIGNED),
                eq("user:" + OWNER_ID),
                any(),
                any());
        assertThat(response.status()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(response.assignedStaffId()).isEqualTo(STAFF_2_ID);
        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst().previousStatus()).isEqualTo("ASSIGNED");
        assertThat(publishedEvents.getFirst().newStatus()).isEqualTo("ASSIGNED");
    }

    @Test
    @DisplayName("assignTicket throws ResourceNotFoundException (404) when ticket does not exist")
    void assignTicket_missingTicket_throwsNotFound() {
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), OWNER))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(propertyOwnershipLookup, maintenanceStaffLookup, statusTransitionService);
    }

    @Test
    @DisplayName("assignTicket throws ForbiddenOperationException (403) for unrelated OWNER before status or staff lookup")
    void assignTicket_unrelatedOwner_throwsForbiddenBeforeStatusOrStaffLookup() {
        // Use RESOLVED status to prove ownership fails with 403 before status transition (409) or staff lookup
        MaintenanceTicket ticket = ticket(TicketStatus.RESOLVED, STAFF_1_ID);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_2_ID), OTHER_OWNER))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(maintenanceStaffLookup, statusTransitionService);
    }

    @Test
    @DisplayName("assignTicket throws ForbiddenOperationException (403) for unrelated AGENT before status or staff lookup")
    void assignTicket_unrelatedAgent_throwsForbiddenBeforeStatusOrStaffLookup() {
        MaintenanceTicket ticket = ticket(TicketStatus.IN_PROGRESS, STAFF_1_ID);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_2_ID), OTHER_AGENT))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(maintenanceStaffLookup, statusTransitionService);
    }

    @Test
    @DisplayName("assignTicket throws ForbiddenOperationException (403) when property ownership cannot be resolved")
    void assignTicket_missingPropertyOwnership_throwsForbidden() {
        MaintenanceTicket ticket = ticket(TicketStatus.OPEN, null);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), OWNER))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(maintenanceStaffLookup, statusTransitionService);
    }

    @ParameterizedTest
    @EnumSource(value = TicketStatus.class, names = {"IN_PROGRESS", "RESOLVED"})
    @DisplayName("assignTicket throws InvalidStatusTransitionException (409) for IN_PROGRESS or RESOLVED tickets")
    void assignTicket_illegalStatus_throwsConflict(TicketStatus status) {
        MaintenanceTicket ticket = ticket(status, STAFF_1_ID);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_2_ID), OWNER))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(ticketRepository, never()).save(any());
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    @DisplayName("assignTicket throws ResourceNotFoundException (404) when target staffId does not exist")
    void assignTicket_missingStaff_throwsNotFound() {
        MaintenanceTicket ticket = ticket(TicketStatus.OPEN, null);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));
        when(maintenanceStaffLookup.findById(STAFF_1_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), OWNER))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(statusTransitionService);
    }

    @Test
    @DisplayName("assignTicket throws IllegalArgumentException (400) when target staff user is disabled")
    void assignTicket_disabledStaff_throwsBadRequest() {
        MaintenanceTicket ticket = ticket(TicketStatus.OPEN, null);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));
        when(maintenanceStaffLookup.findById(STAFF_1_ID))
                .thenReturn(Optional.of(new StaffCandidate(STAFF_1_ID, false, true)));

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), OWNER))
                .isInstanceOf(IllegalArgumentException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(statusTransitionService);
    }

    @Test
    @DisplayName("assignTicket throws IllegalArgumentException (400) when target user lacks MAINTENANCE_STAFF role")
    void assignTicket_nonStaffUser_throwsBadRequest() {
        MaintenanceTicket ticket = ticket(TicketStatus.OPEN, null);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));
        when(maintenanceStaffLookup.findById(STAFF_1_ID))
                .thenReturn(Optional.of(new StaffCandidate(STAFF_1_ID, true, false)));

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), OWNER))
                .isInstanceOf(IllegalArgumentException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(statusTransitionService);
    }

    @Test
    @DisplayName("assignTicket throws InvalidStatusTransitionException (409) when reassigning to the exact same staffId")
    void assignTicket_sameStaffReassignment_throwsConflict() {
        MaintenanceTicket ticket = ticket(TicketStatus.ASSIGNED, STAFF_1_ID);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_ID, AGENT_ID)));

        assertThatThrownBy(() -> service.assignTicket(TICKET_ID, new AssignMaintenanceTicketRequest(STAFF_1_ID), OWNER))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(ticketRepository, never()).save(any());
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    @DisplayName("startTicket moves ASSIGNED -> IN_PROGRESS for the assigned MAINTENANCE_STAFF")
    void startTicket_assignedStaff_movesToInProgressAndPublishesEvent() {
        MaintenanceTicket ticket = ticket(TicketStatus.ASSIGNED, STAFF_1_ID);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceTicketResponse response = service.startTicket(TICKET_ID, STAFF_1);

        verify(ticketRepository).findByIdForUpdate(TICKET_ID);
        verify(ticketRepository).save(ticket);
        verify(statusTransitionService).transition(
                eq("MaintenanceTicket"),
                eq(TICKET_ID),
                eq(TicketStatus.ASSIGNED),
                eq(TicketStatus.IN_PROGRESS),
                eq("user:" + STAFF_1_ID),
                any(),
                any());
        assertThat(response.status()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(response.assignedStaffId()).isEqualTo(STAFF_1_ID);
        assertThat(response.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst().previousStatus()).isEqualTo("ASSIGNED");
        assertThat(publishedEvents.getFirst().newStatus()).isEqualTo("IN_PROGRESS");
    }

    @Test
    @DisplayName("resolveTicket moves IN_PROGRESS -> RESOLVED for the assigned MAINTENANCE_STAFF")
    void resolveTicket_assignedStaff_movesToResolvedAndPublishesEvent() {
        MaintenanceTicket ticket = ticket(TicketStatus.IN_PROGRESS, STAFF_1_ID);
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceTicketResponse response = service.resolveTicket(TICKET_ID, STAFF_1);

        verify(ticketRepository).findByIdForUpdate(TICKET_ID);
        verify(ticketRepository).save(ticket);
        verify(statusTransitionService).transition(
                eq("MaintenanceTicket"),
                eq(TICKET_ID),
                eq(TicketStatus.IN_PROGRESS),
                eq(TicketStatus.RESOLVED),
                eq("user:" + STAFF_1_ID),
                any(),
                any());
        assertThat(response.status()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(response.assignedStaffId()).isEqualTo(STAFF_1_ID);
        assertThat(response.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst().previousStatus()).isEqualTo("IN_PROGRESS");
        assertThat(publishedEvents.getFirst().newStatus()).isEqualTo("RESOLVED");
    }

    @Test
    @DisplayName("startTicket and resolveTicket throw ResourceNotFoundException (404) when ticket is missing")
    void startAndResolve_missingTicket_throwNotFound() {
        when(ticketRepository.findByIdForUpdate(TICKET_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.startTicket(TICKET_ID, STAFF_1))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.resolveTicket(TICKET_ID, STAFF_1))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(statusTransitionService);
    }

    @Test
    @DisplayName("startTicket and resolveTicket throw ForbiddenOperationException (403) for non-assigned staff")
    void startAndResolve_otherStaff_throwForbidden() {
        when(ticketRepository.findByIdForUpdate(TICKET_ID))
                .thenReturn(Optional.of(ticket(TicketStatus.ASSIGNED, STAFF_1_ID)));

        assertThatThrownBy(() -> service.startTicket(TICKET_ID, STAFF_2))
                .isInstanceOf(ForbiddenOperationException.class);

        when(ticketRepository.findByIdForUpdate(TICKET_ID))
                .thenReturn(Optional.of(ticket(TicketStatus.IN_PROGRESS, STAFF_1_ID)));

        assertThatThrownBy(() -> service.resolveTicket(TICKET_ID, STAFF_2))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(statusTransitionService);
    }

    @Test
    @DisplayName("startTicket and resolveTicket throw ForbiddenOperationException (403) on unassigned OPEN ticket")
    void startAndResolve_unassignedOpenTicket_throwForbidden() {
        when(ticketRepository.findByIdForUpdate(TICKET_ID))
                .thenReturn(Optional.of(ticket(TicketStatus.OPEN, null)));

        assertThatThrownBy(() -> service.startTicket(TICKET_ID, STAFF_1))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.resolveTicket(TICKET_ID, STAFF_1))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(statusTransitionService);
    }

    @ParameterizedTest
    @EnumSource(value = TicketStatus.class, names = {"IN_PROGRESS", "RESOLVED"})
    @DisplayName("startTicket throws InvalidStatusTransitionException (409) when already IN_PROGRESS or RESOLVED")
    void startTicket_illegalStatus_throwsConflict(TicketStatus status) {
        when(ticketRepository.findByIdForUpdate(TICKET_ID))
                .thenReturn(Optional.of(ticket(status, STAFF_1_ID)));

        assertThatThrownBy(() -> service.startTicket(TICKET_ID, STAFF_1))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(ticketRepository, never()).save(any());
        assertThat(publishedEvents).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = TicketStatus.class, names = {"ASSIGNED", "RESOLVED"})
    @DisplayName("resolveTicket throws InvalidStatusTransitionException (409) when still ASSIGNED or already RESOLVED")
    void resolveTicket_illegalStatus_throwsConflict(TicketStatus status) {
        when(ticketRepository.findByIdForUpdate(TICKET_ID))
                .thenReturn(Optional.of(ticket(status, STAFF_1_ID)));

        assertThatThrownBy(() -> service.resolveTicket(TICKET_ID, STAFF_1))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(ticketRepository, never()).save(any());
        assertThat(publishedEvents).isEmpty();
    }

    private static MaintenanceTicket ticket(TicketStatus status, Long assignedStaffId) {
        MaintenanceTicket ticket = MaintenanceTicket.open(
                PROPERTY_ID,
                CONTRACT_ID,
                TENANT_ID,
                TicketCategory.PLUMBING,
                TicketPriority.HIGH,
                "Leaking bathroom pipe",
                "Water leaks under sink.",
                null,
                CREATED_AT);
        ticket.setId(TICKET_ID);
        ticket.setStatus(status);
        ticket.setAssignedStaffId(assignedStaffId);
        return ticket;
    }
}
