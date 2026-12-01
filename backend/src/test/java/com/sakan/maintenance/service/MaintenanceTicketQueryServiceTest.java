package com.sakan.maintenance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.MaintenanceTicketHistory;
import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.dto.MaintenanceTicketHistoryResponse;
import com.sakan.maintenance.dto.MaintenanceTicketQuery;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.dto.MaintenanceTicketSortBy;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;
import com.sakan.maintenance.service.PropertyOwnershipLookup.PropertyParties;
import com.sakan.support.tags.UnitTest;

@UnitTest
@ExtendWith(MockitoExtension.class)
class MaintenanceTicketQueryServiceTest {

    private static final long TICKET_ID = 900L;
    private static final long PROPERTY_A_ID = 100L;
    private static final long PROPERTY_B_ID = 200L;
    private static final long CONTRACT_ID = 500L;
    private static final long TENANT_1_ID = 30L;
    private static final long TENANT_2_ID = 31L;
    private static final long OWNER_A_ID = 10L;
    private static final long OWNER_B_ID = 11L;
    private static final long AGENT_A_ID = 20L;
    private static final long AGENT_B_ID = 21L;
    private static final long STAFF_1_ID = 40L;
    private static final long STAFF_2_ID = 41L;
    private static final long ADMIN_ID = 1L;
    private static final Instant CREATED_AT = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant ASSIGNED_AT = Instant.parse("2026-12-01T09:00:00Z");

    private static final AuthenticatedUser TENANT_1 =
            new AuthenticatedUser(TENANT_1_ID, Set.of(AuthenticatedUser.BUYER_TENANT));
    private static final AuthenticatedUser TENANT_2 =
            new AuthenticatedUser(TENANT_2_ID, Set.of(AuthenticatedUser.BUYER_TENANT));
    private static final AuthenticatedUser OWNER_A =
            new AuthenticatedUser(OWNER_A_ID, Set.of(AuthenticatedUser.OWNER));
    private static final AuthenticatedUser OWNER_B =
            new AuthenticatedUser(OWNER_B_ID, Set.of(AuthenticatedUser.OWNER));
    private static final AuthenticatedUser AGENT_A =
            new AuthenticatedUser(AGENT_A_ID, Set.of(AuthenticatedUser.AGENT));
    private static final AuthenticatedUser AGENT_B =
            new AuthenticatedUser(AGENT_B_ID, Set.of(AuthenticatedUser.AGENT));
    private static final AuthenticatedUser STAFF_1 =
            new AuthenticatedUser(STAFF_1_ID, Set.of("MAINTENANCE_STAFF"));
    private static final AuthenticatedUser STAFF_2 =
            new AuthenticatedUser(STAFF_2_ID, Set.of("MAINTENANCE_STAFF"));
    private static final AuthenticatedUser ADMIN =
            new AuthenticatedUser(ADMIN_ID, Set.of(AuthenticatedUser.ADMIN));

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

    @Mock
    private StatusTransitionService statusTransitionService;

    private MaintenanceTicketService service;

    @BeforeEach
    void setUp() {
        service = new MaintenanceTicketServiceImpl(
                ticketRepository,
                historyRepository,
                activeLeaseLookup,
                propertyOwnershipLookup,
                maintenanceStaffLookup,
                statusTransitionService,
                Clock.fixed(ASSIGNED_AT, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("getTicketById and getTicketHistory throw ResourceNotFoundException (404) when ticket is missing")
    void getByIdAndHistory_missingTicket_throwNotFound() {
        when(ticketRepository.findById(TICKET_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTicketById(TICKET_ID, ADMIN))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.getTicketHistory(TICKET_ID, ADMIN))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(historyRepository);
    }

    @Test
    @DisplayName("getTicketById and getTicketHistory succeed for owning tenant, owner, agent, assigned staff, and admin")
    void getByIdAndHistory_inScopeActors_returnTicketAndOrderedHistory() {
        MaintenanceTicket assigned = ticket(TICKET_ID, PROPERTY_A_ID, TENANT_1_ID, TicketStatus.ASSIGNED, STAFF_1_ID);
        MaintenanceTicketHistory h2 = historyEntry(2L, TicketStatus.OPEN, TicketStatus.ASSIGNED, STAFF_1_ID, "user:10", ASSIGNED_AT);
        MaintenanceTicketHistory h1 = historyEntry(1L, null, TicketStatus.OPEN, null, "user:30", CREATED_AT);

        when(ticketRepository.findById(TICKET_ID)).thenReturn(Optional.of(assigned));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_A_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_A_ID, AGENT_A_ID)));
        when(historyRepository.findByTicketIdOrderByOccurredAtDescIdDesc(TICKET_ID))
                .thenReturn(List.of(h2, h1));

        for (AuthenticatedUser actor : List.of(TENANT_1, OWNER_A, AGENT_A, STAFF_1, ADMIN)) {
            MaintenanceTicketResponse response = service.getTicketById(TICKET_ID, actor);
            assertThat(response.id()).isEqualTo(TICKET_ID);
            assertThat(response.propertyId()).isEqualTo(PROPERTY_A_ID);

            List<MaintenanceTicketHistoryResponse> history = service.getTicketHistory(TICKET_ID, actor);
            assertThat(history).hasSize(2);
            assertThat(history.get(0).id()).isEqualTo(2L);
            assertThat(history.get(0).newStatus()).isEqualTo(TicketStatus.ASSIGNED);
            assertThat(history.get(0).assignedStaffId()).isEqualTo(STAFF_1_ID);
            assertThat(history.get(1).id()).isEqualTo(1L);
            assertThat(history.get(1).previousStatus()).isNull();
            assertThat(history.get(1).newStatus()).isEqualTo(TicketStatus.OPEN);
        }
    }

    @Test
    @DisplayName("getTicketHistory returns empty list when an in-scope ticket has no history rows")
    void getTicketHistory_noRows_returnsEmptyList() {
        MaintenanceTicket open = ticket(TICKET_ID, PROPERTY_A_ID, TENANT_1_ID, TicketStatus.OPEN, null);
        when(ticketRepository.findById(TICKET_ID)).thenReturn(Optional.of(open));
        when(historyRepository.findByTicketIdOrderByOccurredAtDescIdDesc(TICKET_ID)).thenReturn(List.of());

        List<MaintenanceTicketHistoryResponse> history = service.getTicketHistory(TICKET_ID, TENANT_1);

        assertThat(history).isEmpty();
    }

    @Test
    @DisplayName("getTicketById and getTicketHistory reject out-of-scope tenant, owner, agent, and staff with 403 without reading history")
    void getByIdAndHistory_outOfScopeActors_throwForbiddenWithoutFetchingHistory() {
        MaintenanceTicket assigned = ticket(TICKET_ID, PROPERTY_A_ID, TENANT_1_ID, TicketStatus.ASSIGNED, STAFF_1_ID);
        when(ticketRepository.findById(TICKET_ID)).thenReturn(Optional.of(assigned));
        when(propertyOwnershipLookup.findOwnership(PROPERTY_A_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_A_ID, AGENT_A_ID)));

        for (AuthenticatedUser unauthorized : List.of(TENANT_2, OWNER_B, AGENT_B, STAFF_2)) {
            assertThatThrownBy(() -> service.getTicketById(TICKET_ID, unauthorized))
                    .isInstanceOf(ForbiddenOperationException.class);
            assertThatThrownBy(() -> service.getTicketHistory(TICKET_ID, unauthorized))
                    .isInstanceOf(ForbiddenOperationException.class);
        }

        MaintenanceTicket unassignedOpen = ticket(TICKET_ID, PROPERTY_A_ID, TENANT_1_ID, TicketStatus.OPEN, null);
        when(ticketRepository.findById(TICKET_ID)).thenReturn(Optional.of(unassignedOpen));

        assertThatThrownBy(() -> service.getTicketById(TICKET_ID, STAFF_1))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.getTicketHistory(TICKET_ID, STAFF_1))
                .isInstanceOf(ForbiddenOperationException.class);

        verifyNoInteractions(historyRepository);
    }

    @Test
    @DisplayName("listTickets short-circuits with empty PageResponse when OWNER or AGENT manages zero properties")
    void listTickets_managerWithZeroProperties_returnsEmptyWithoutQueryingRepository() {
        MaintenanceTicketQuery query = defaultQuery(null);
        when(propertyOwnershipLookup.findManagedPropertyIds(OWNER_A_ID)).thenReturn(List.of());
        when(propertyOwnershipLookup.findManagedPropertyIds(AGENT_A_ID)).thenReturn(List.of());

        PageResponse<MaintenanceTicketResponse> ownerPage = service.listTickets(query, OWNER_A);
        PageResponse<MaintenanceTicketResponse> agentPage = service.listTickets(query, AGENT_A);

        assertThat(ownerPage.content()).isEmpty();
        assertThat(ownerPage.totalElements()).isZero();
        assertThat(agentPage.content()).isEmpty();
        assertThat(agentPage.totalElements()).isZero();
        verify(ticketRepository, never()).findAll(ArgumentMatchers.<Specification<MaintenanceTicket>>any(), any(Pageable.class));
    }

    @Test
    @DisplayName("listTickets with out-of-scope propertyId throws ForbiddenOperationException (403) for owner, agent, tenant, and staff")
    void listTickets_outOfScopePropertyIdFilter_throwsForbidden() {
        MaintenanceTicketQuery propBQuery = defaultQuery(PROPERTY_B_ID);

        when(propertyOwnershipLookup.findOwnership(PROPERTY_B_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_B_ID, AGENT_B_ID)));
        when(activeLeaseLookup.findActiveContractId(TENANT_1_ID, PROPERTY_B_ID)).thenReturn(Optional.empty());
        when(ticketRepository.existsByTenantIdAndPropertyId(TENANT_1_ID, PROPERTY_B_ID)).thenReturn(false);
        when(ticketRepository.existsByAssignedStaffIdAndPropertyId(STAFF_1_ID, PROPERTY_B_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.listTickets(propBQuery, OWNER_A))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.listTickets(propBQuery, AGENT_A))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.listTickets(propBQuery, TENANT_1))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.listTickets(propBQuery, STAFF_1))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(ticketRepository, never()).findAll(ArgumentMatchers.<Specification<MaintenanceTicket>>any(), any(Pageable.class));
    }

    @Test
    @DisplayName("listTickets with in-scope propertyId succeeds for admin, managing owner/agent, tenant (active lease or prior ticket), and assigned staff")
    void listTickets_inScopePropertyIdFilter_returnsPagedResults() {
        MaintenanceTicket ticket = ticket(TICKET_ID, PROPERTY_A_ID, TENANT_1_ID, TicketStatus.ASSIGNED, STAFF_1_ID);
        PageImpl<MaintenanceTicket> page = new PageImpl<>(List.of(ticket), PageRequest.of(0, 20), 1);
        MaintenanceTicketQuery propAQuery = defaultQuery(PROPERTY_A_ID);

        when(ticketRepository.findAll(ArgumentMatchers.<Specification<MaintenanceTicket>>any(), any(Pageable.class)))
                .thenReturn(page);
        when(propertyOwnershipLookup.findOwnership(PROPERTY_A_ID))
                .thenReturn(Optional.of(new PropertyParties(OWNER_A_ID, AGENT_A_ID)));
        // Active lease short-circuit or prior-ticket fallback are both valid for tenants
        lenient().when(activeLeaseLookup.findActiveContractId(TENANT_1_ID, PROPERTY_A_ID))
                .thenReturn(Optional.of(CONTRACT_ID));
        lenient().when(ticketRepository.existsByTenantIdAndPropertyId(TENANT_1_ID, PROPERTY_A_ID)).thenReturn(true);
        when(ticketRepository.existsByAssignedStaffIdAndPropertyId(STAFF_1_ID, PROPERTY_A_ID)).thenReturn(true);

        for (AuthenticatedUser actor : List.of(ADMIN, OWNER_A, AGENT_A, TENANT_1, STAFF_1)) {
            PageResponse<MaintenanceTicketResponse> result = service.listTickets(propAQuery, actor);
            assertThat(result.content()).hasSize(1);
            assertThat(result.content().getFirst().id()).isEqualTo(TICKET_ID);
            assertThat(result.totalElements()).isEqualTo(1);
        }

        // Tenant with expired/missing active lease can still filter propertyId if they have prior tickets there
        when(activeLeaseLookup.findActiveContractId(TENANT_2_ID, PROPERTY_A_ID)).thenReturn(Optional.empty());
        when(ticketRepository.existsByTenantIdAndPropertyId(TENANT_2_ID, PROPERTY_A_ID)).thenReturn(true);

        PageResponse<MaintenanceTicketResponse> priorTicketTenantResult = service.listTickets(propAQuery, TENANT_2);
        assertThat(priorTicketTenantResult.content()).hasSize(1);
    }

    @Test
    @DisplayName("listTickets for ADMIN maps pagination metadata across all properties")
    void listTickets_adminAllProperties_mapsPaginationMetadata() {
        MaintenanceTicket t1 = ticket(901L, PROPERTY_A_ID, TENANT_1_ID, TicketStatus.OPEN, null);
        MaintenanceTicket t2 = ticket(902L, PROPERTY_B_ID, TENANT_2_ID, TicketStatus.RESOLVED, STAFF_2_ID);
        PageImpl<MaintenanceTicket> page = new PageImpl<>(List.of(t1, t2), PageRequest.of(1, 2), 5);
        MaintenanceTicketQuery query = new MaintenanceTicketQuery(
                null, null, null, null, MaintenanceTicketSortBy.CREATED_AT, Sort.Direction.DESC, 1, 2);

        when(ticketRepository.findAll(ArgumentMatchers.<Specification<MaintenanceTicket>>any(), any(Pageable.class)))
                .thenReturn(page);

        PageResponse<MaintenanceTicketResponse> result = service.listTickets(query, ADMIN);

        assertThat(result.content()).extracting(MaintenanceTicketResponse::id).containsExactly(901L, 902L);
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(2);
        assertThat(result.totalElements()).isEqualTo(5);
        assertThat(result.totalPages()).isEqualTo(3);
    }

    @Test
    @DisplayName("listTickets rejects non-positive propertyId (0 and negative) with IllegalArgumentException")
    void listTickets_nonPositivePropertyId_throwsBadRequest() {
        assertThatThrownBy(() -> service.listTickets(defaultQuery(0L), ADMIN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("propertyId");
        assertThatThrownBy(() -> service.listTickets(defaultQuery(-5L), TENANT_1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("propertyId");

        verifyNoInteractions(ticketRepository, propertyOwnershipLookup, activeLeaseLookup);
    }

    @Test
    @DisplayName("listTickets preserves tenant visibility for multi-role OWNER + BUYER_TENANT and rejects unrelated propertyId")
    void listTickets_multiRoleOwnerAndTenant_retainsTenantScopeWithoutFalseShortCircuit() {
        long leasedPropertyId = 50L;
        long managedPropertyId = 99L;
        long unrelatedPropertyId = 77L;
        AuthenticatedUser ownerAndTenant = new AuthenticatedUser(
                TENANT_1_ID, Set.of(AuthenticatedUser.OWNER, AuthenticatedUser.BUYER_TENANT));
        MaintenanceTicket tenantTicket = ticket(910L, leasedPropertyId, TENANT_1_ID, TicketStatus.OPEN, null);
        PageImpl<MaintenanceTicket> tenantPage = new PageImpl<>(List.of(tenantTicket), PageRequest.of(0, 20), 1);

        when(ticketRepository.findAll(ArgumentMatchers.<Specification<MaintenanceTicket>>any(), any(Pageable.class)))
                .thenReturn(tenantPage);

        // Managing 0 properties must not short-circuit away BUYER_TENANT tickets
        when(propertyOwnershipLookup.findManagedPropertyIds(TENANT_1_ID)).thenReturn(List.of());
        PageResponse<MaintenanceTicketResponse> zeroManagedResult = service.listTickets(defaultQuery(null), ownerAndTenant);
        assertThat(zeroManagedResult.content()).extracting(MaintenanceTicketResponse::id).containsExactly(910L);

        // Managing Property 99 while renting Property 50 still lists tickets and authorizes ?propertyId=50
        when(propertyOwnershipLookup.findManagedPropertyIds(TENANT_1_ID)).thenReturn(List.of(managedPropertyId));
        when(propertyOwnershipLookup.findOwnership(leasedPropertyId))
                .thenReturn(Optional.of(new PropertyParties(OWNER_B_ID, AGENT_B_ID)));
        when(activeLeaseLookup.findActiveContractId(TENANT_1_ID, leasedPropertyId))
                .thenReturn(Optional.of(CONTRACT_ID));

        PageResponse<MaintenanceTicketResponse> unfilteredResult = service.listTickets(defaultQuery(null), ownerAndTenant);
        assertThat(unfilteredResult.content()).hasSize(1);

        PageResponse<MaintenanceTicketResponse> leasedFilterResult =
                service.listTickets(defaultQuery(leasedPropertyId), ownerAndTenant);
        assertThat(leasedFilterResult.content()).extracting(MaintenanceTicketResponse::id).containsExactly(910L);

        // Unrelated Property 77 (neither managed nor leased/submitted) must still throw 403
        when(propertyOwnershipLookup.findOwnership(unrelatedPropertyId))
                .thenReturn(Optional.of(new PropertyParties(OWNER_B_ID, AGENT_B_ID)));
        when(activeLeaseLookup.findActiveContractId(TENANT_1_ID, unrelatedPropertyId)).thenReturn(Optional.empty());
        when(ticketRepository.existsByTenantIdAndPropertyId(TENANT_1_ID, unrelatedPropertyId)).thenReturn(false);

        assertThatThrownBy(() -> service.listTickets(defaultQuery(unrelatedPropertyId), ownerAndTenant))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    @DisplayName("listTickets unions managed properties and assigned tickets for multi-role OWNER + MAINTENANCE_STAFF")
    void listTickets_multiRoleOwnerAndStaff_combinesManagedAndAssignedScopes() {
        long managedPropertyId = 99L;
        long assignedPropertyId = 50L;
        AuthenticatedUser ownerAndStaff = new AuthenticatedUser(
                STAFF_1_ID, Set.of(AuthenticatedUser.OWNER, "MAINTENANCE_STAFF"));
        MaintenanceTicket managedTicket = ticket(920L, managedPropertyId, TENANT_1_ID, TicketStatus.OPEN, null);
        MaintenanceTicket assignedTicket = ticket(921L, assignedPropertyId, TENANT_2_ID, TicketStatus.ASSIGNED, STAFF_1_ID);
        PageImpl<MaintenanceTicket> combinedPage =
                new PageImpl<>(List.of(managedTicket, assignedTicket), PageRequest.of(0, 20), 2);

        when(propertyOwnershipLookup.findManagedPropertyIds(STAFF_1_ID)).thenReturn(List.of(managedPropertyId));
        when(ticketRepository.findAll(ArgumentMatchers.<Specification<MaintenanceTicket>>any(), any(Pageable.class)))
                .thenReturn(combinedPage);

        PageResponse<MaintenanceTicketResponse> unfiltered = service.listTickets(defaultQuery(null), ownerAndStaff);
        assertThat(unfiltered.content()).extracting(MaintenanceTicketResponse::id).containsExactly(920L, 921L);

        when(propertyOwnershipLookup.findOwnership(assignedPropertyId))
                .thenReturn(Optional.of(new PropertyParties(OWNER_B_ID, AGENT_B_ID)));
        when(ticketRepository.existsByAssignedStaffIdAndPropertyId(STAFF_1_ID, assignedPropertyId)).thenReturn(true);

        PageResponse<MaintenanceTicketResponse> staffFiltered =
                service.listTickets(defaultQuery(assignedPropertyId), ownerAndStaff);
        assertThat(staffFiltered.content()).hasSize(2);
    }

    private static MaintenanceTicketQuery defaultQuery(Long propertyId) {
        return new MaintenanceTicketQuery(
                propertyId, null, null, null, MaintenanceTicketSortBy.CREATED_AT, Sort.Direction.DESC, 0, 20);
    }

    private static MaintenanceTicket ticket(
            long id, long propertyId, long tenantId, TicketStatus status, Long assignedStaffId) {
        MaintenanceTicket ticket = MaintenanceTicket.open(
                propertyId,
                CONTRACT_ID,
                tenantId,
                TicketCategory.PLUMBING,
                TicketPriority.HIGH,
                "Pipe leak",
                "Leaking pipe under sink",
                null,
                CREATED_AT);
        ticket.setId(id);
        ticket.setStatus(status);
        ticket.setAssignedStaffId(assignedStaffId);
        return ticket;
    }

    private static MaintenanceTicketHistory historyEntry(
            long id,
            TicketStatus previousStatus,
            TicketStatus newStatus,
            Long assignedStaffId,
            String changedBy,
            Instant occurredAt) {
        MaintenanceTicketHistory entry = MaintenanceTicketHistory.record(
                TICKET_ID, previousStatus, newStatus, assignedStaffId, changedBy, occurredAt);
        entry.setId(id);
        return entry;
    }
}
