package com.sakan.maintenance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;
import com.sakan.support.tags.UnitTest;

@UnitTest
@ExtendWith(MockitoExtension.class)
class MaintenanceTicketServiceTest {

    private static final long TENANT_ID = 30L;
    private static final long PROPERTY_ID = 100L;
    private static final long CONTRACT_ID = 500L;
    private static final long TICKET_ID = 900L;
    private static final Instant FIXED_NOW = Instant.parse("2026-12-01T10:15:30Z");

    private static final AuthenticatedUser TENANT =
            new AuthenticatedUser(TENANT_ID, Set.of(AuthenticatedUser.BUYER_TENANT));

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
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        service = new MaintenanceTicketServiceImpl(
                ticketRepository,
                historyRepository,
                activeLeaseLookup,
                propertyOwnershipLookup,
                maintenanceStaffLookup,
                statusTransitionService,
                fixedClock);
    }

    @Test
    @DisplayName("submitTicket with ACTIVE contract and preferredVisitTime saves OPEN ticket and publishes initial status")
    void submitTicket_withActiveContractAndPreferredVisitTime_persistsOpenTicketAndPublishesEvent() {
        CreateMaintenanceTicketRequest request = new CreateMaintenanceTicketRequest(
                PROPERTY_ID,
                TicketCategory.PLUMBING,
                TicketPriority.HIGH,
                "Leaking kitchen sink",
                "Water drips continuously under the kitchen sink cabinet.",
                "Weekdays 18:00-20:00");

        stubActiveLeaseAndSave();

        MaintenanceTicketResponse response = service.submitTicket(request, TENANT);

        verify(activeLeaseLookup).findActiveContractId(TENANT_ID, PROPERTY_ID);

        ArgumentCaptor<MaintenanceTicket> captor = ArgumentCaptor.forClass(MaintenanceTicket.class);
        verify(ticketRepository).save(captor.capture());
        MaintenanceTicket saved = captor.getValue();

        assertThat(saved.getPropertyId()).isEqualTo(PROPERTY_ID);
        assertThat(saved.getContractId()).isEqualTo(CONTRACT_ID);
        assertThat(saved.getTenantId()).isEqualTo(TENANT_ID);
        assertThat(saved.getAssignedStaffId()).isNull();
        assertThat(saved.getCategory()).isEqualTo(TicketCategory.PLUMBING);
        assertThat(saved.getPriority()).isEqualTo(TicketPriority.HIGH);
        assertThat(saved.getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(saved.getTitle()).isEqualTo("Leaking kitchen sink");
        assertThat(saved.getDescription()).isEqualTo("Water drips continuously under the kitchen sink cabinet.");
        assertThat(saved.getPreferredVisitTime()).isEqualTo("Weekdays 18:00-20:00");
        assertThat(saved.getCreatedAt()).isEqualTo(FIXED_NOW);
        assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_NOW);

        verify(statusTransitionService).publishInitialStatus(
                "MaintenanceTicket", TICKET_ID, TicketStatus.OPEN, "user:" + TENANT_ID);

        assertThat(response.id()).isEqualTo(TICKET_ID);
        assertThat(response.propertyId()).isEqualTo(PROPERTY_ID);
        assertThat(response.contractId()).isEqualTo(CONTRACT_ID);
        assertThat(response.tenantId()).isEqualTo(TENANT_ID);
        assertThat(response.assignedStaffId()).isNull();
        assertThat(response.category()).isEqualTo(TicketCategory.PLUMBING);
        assertThat(response.priority()).isEqualTo(TicketPriority.HIGH);
        assertThat(response.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(response.title()).isEqualTo("Leaking kitchen sink");
        assertThat(response.description()).isEqualTo("Water drips continuously under the kitchen sink cabinet.");
        assertThat(response.preferredVisitTime()).isEqualTo("Weekdays 18:00-20:00");
        assertThat(response.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(response.updatedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    @DisplayName("submitTicket with ACTIVE contract and null preferredVisitTime succeeds with null visit time")
    void submitTicket_withActiveContractAndNullPreferredVisitTime_persistsNullVisitTime() {
        CreateMaintenanceTicketRequest request = new CreateMaintenanceTicketRequest(
                PROPERTY_ID,
                TicketCategory.ELECTRICAL,
                TicketPriority.MEDIUM,
                "Bedroom outlet dead",
                "Wall outlet next to the window has no power.",
                null);

        stubActiveLeaseAndSave();

        MaintenanceTicketResponse response = service.submitTicket(request, TENANT);

        verify(activeLeaseLookup).findActiveContractId(TENANT_ID, PROPERTY_ID);

        ArgumentCaptor<MaintenanceTicket> captor = ArgumentCaptor.forClass(MaintenanceTicket.class);
        verify(ticketRepository).save(captor.capture());
        assertThat(captor.getValue().getPreferredVisitTime()).isNull();
        assertThat(captor.getValue().getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(captor.getValue().getAssignedStaffId()).isNull();

        verify(statusTransitionService).publishInitialStatus(
                "MaintenanceTicket", TICKET_ID, TicketStatus.OPEN, "user:" + TENANT_ID);

        assertThat(response.id()).isEqualTo(TICKET_ID);
        assertThat(response.contractId()).isEqualTo(CONTRACT_ID);
        assertThat(response.tenantId()).isEqualTo(TENANT_ID);
        assertThat(response.assignedStaffId()).isNull();
        assertThat(response.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(response.preferredVisitTime()).isNull();
    }

    @Test
    @DisplayName("submitTicket trims title/description and normalizes whitespace-only preferredVisitTime to null")
    void submitTicket_trimsTextAndNormalizesBlankPreferredVisitTimeToNull() {
        CreateMaintenanceTicketRequest request = new CreateMaintenanceTicketRequest(
                PROPERTY_ID,
                TicketCategory.PLUMBING,
                TicketPriority.MEDIUM,
                "   Leaking faucet   ",
                "   Bathroom faucet drips steadily.   ",
                "   \t  ");

        stubActiveLeaseAndSave();

        MaintenanceTicketResponse response = service.submitTicket(request, TENANT);

        ArgumentCaptor<MaintenanceTicket> captor = ArgumentCaptor.forClass(MaintenanceTicket.class);
        verify(ticketRepository).save(captor.capture());
        MaintenanceTicket saved = captor.getValue();

        assertThat(saved.getTitle()).isEqualTo("Leaking faucet");
        assertThat(saved.getDescription()).isEqualTo("Bathroom faucet drips steadily.");
        assertThat(saved.getPreferredVisitTime()).isNull();
        assertThat(response.title()).isEqualTo("Leaking faucet");
        assertThat(response.description()).isEqualTo("Bathroom faucet drips steadily.");
        assertThat(response.preferredVisitTime()).isNull();
    }

    @Test
    @DisplayName("submitTicket without ACTIVE contract throws ForbiddenOperationException without saving or publishing")
    void submitTicket_noActiveContract_throwsForbiddenWithoutSavingOrPublishing() {
        CreateMaintenanceTicketRequest request = new CreateMaintenanceTicketRequest(
                PROPERTY_ID,
                TicketCategory.HVAC,
                TicketPriority.URGENT,
                "AC stopped cooling",
                "Living room split unit blows warm air.",
                "Anytime today");

        when(activeLeaseLookup.findActiveContractId(TENANT_ID, PROPERTY_ID))
                .thenReturn(Optional.empty());

        // Maps to 403 Forbidden RFC 7807 ProblemDetail in GlobalExceptionHandler (no 404 property enumeration leak)
        assertThatThrownBy(() -> service.submitTicket(request, TENANT))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(activeLeaseLookup).findActiveContractId(TENANT_ID, PROPERTY_ID);
        verifyNoInteractions(ticketRepository, statusTransitionService);
    }

    @ParameterizedTest
    @EnumSource(TicketPriority.class)
    @DisplayName("submitTicket accepts every TicketPriority value")
    void submitTicket_acceptsAllPriorities(TicketPriority priority) {
        CreateMaintenanceTicketRequest request = new CreateMaintenanceTicketRequest(
                PROPERTY_ID,
                TicketCategory.GENERAL,
                priority,
                "Priority check " + priority.name(),
                "Testing valid submission for priority " + priority.name(),
                null);

        stubActiveLeaseAndSave();

        MaintenanceTicketResponse response = service.submitTicket(request, TENANT);

        assertThat(response.priority()).isEqualTo(priority);
        assertThat(response.status()).isEqualTo(TicketStatus.OPEN);
        verify(statusTransitionService).publishInitialStatus(
                "MaintenanceTicket", TICKET_ID, TicketStatus.OPEN, "user:" + TENANT_ID);
    }

    @ParameterizedTest
    @EnumSource(TicketCategory.class)
    @DisplayName("submitTicket accepts every TicketCategory value")
    void submitTicket_acceptsAllCategories(TicketCategory category) {
        CreateMaintenanceTicketRequest request = new CreateMaintenanceTicketRequest(
                PROPERTY_ID,
                category,
                TicketPriority.LOW,
                "Category check " + category.name(),
                "Testing valid submission for category " + category.name(),
                null);

        stubActiveLeaseAndSave();

        MaintenanceTicketResponse response = service.submitTicket(request, TENANT);

        assertThat(response.category()).isEqualTo(category);
        assertThat(response.status()).isEqualTo(TicketStatus.OPEN);
        verify(statusTransitionService).publishInitialStatus(
                "MaintenanceTicket", TICKET_ID, TicketStatus.OPEN, "user:" + TENANT_ID);
    }

    private void stubActiveLeaseAndSave() {
        when(activeLeaseLookup.findActiveContractId(TENANT_ID, PROPERTY_ID))
                .thenReturn(Optional.of(CONTRACT_ID));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(inv -> {
            MaintenanceTicket ticket = inv.getArgument(0);
            ticket.setId(TICKET_ID);
            return ticket;
        });
    }
}
