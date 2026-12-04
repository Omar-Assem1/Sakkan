package com.sakan.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.domain.Currency;
import com.sakan.common.event.StatusChangedEvent;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.contract.service.ContractService;
import com.sakan.contract.service.OfferClient;
import com.sakan.contract.service.PropertyOwnershipChecker;
import com.sakan.contract.service.PropertyOwnershipChecker.PropertyParties;
import com.sakan.payment.service.PaymentScheduleService;
import com.sakan.payment.service.ScheduleCommand;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@ExtendWith(MockitoExtension.class)
class ContractActivationServiceTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private ContractRepository contractRepository;

    @Mock
    private OfferClient offerClient;

    @Mock
    private PropertyOwnershipChecker propertyOwnershipChecker;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private PaymentScheduleService paymentScheduleService;

    private List<Object> publishedEvents;
    private ContractService contractService;

    @BeforeEach
    void setUp() {
        publishedEvents = new ArrayList<>();
        StatusTransitionService statusTransitionService = new StatusTransitionService(publishedEvents::add);
        contractService = new ContractService(
                contractRepository,
                offerClient,
                propertyOwnershipChecker,
                currentUserProvider,
                FIXED_CLOCK,
                statusTransitionService,
                paymentScheduleService);
    }

    @Test
    @DisplayName("Activating DRAFT contract sets ACTIVE, uses findByIdForUpdate, publishes StatusChangedEvent, and calls schedule generator once")
    void activate_draftContractByOwner_setsActivePublishesEventAndCallsScheduleOnce() {
        Contract draft = draftContract(42L, 50L, 10L, 20L);
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(10L, Set.of(AuthenticatedUser.OWNER)));
        when(contractRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(draft));
        when(propertyOwnershipChecker.findParties(50L, 10L))
                .thenReturn(Optional.of(new PropertyParties(10L, 11L)));
        when(contractRepository.save(any(Contract.class))).thenAnswer(inv -> inv.getArgument(0));

        ContractResponse response = contractService.activate(42L);

        assertThat(response.status()).isEqualTo(ContractStatus.ACTIVE);
        verify(contractRepository).findByIdForUpdate(42L);
        verify(contractRepository, never()).findById(any());

        ArgumentCaptor<ScheduleCommand> cmdCaptor = ArgumentCaptor.forClass(ScheduleCommand.class);
        verify(paymentScheduleService, times(1)).createSchedule(cmdCaptor.capture());
        ScheduleCommand command = cmdCaptor.getValue();
        assertThat(command.contractId()).isEqualTo(42L);
        assertThat(command.startDate()).isEqualTo(draft.getStartDate());
        assertThat(command.endDate()).isEqualTo(draft.getEndDate());
        assertThat(command.monthlyRent().compareTo(draft.getMonthlyRent())).isZero();
        assertThat(command.currency()).isEqualTo(Currency.EGP);

        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst()).isInstanceOfSatisfying(StatusChangedEvent.class, event -> {
            assertThat(event.entityType()).isEqualTo("Contract");
            assertThat(event.entityId()).isEqualTo("42");
            assertThat(event.previousStatus()).isEqualTo("DRAFT");
            assertThat(event.newStatus()).isEqualTo("ACTIVE");
        });
    }

    @Test
    @DisplayName("Activating an already ACTIVE contract throws InvalidStatusTransitionException and never calls schedule generator")
    void activate_alreadyActiveContract_throwsInvalidStatusTransitionAndNeverCallsGenerator() {
        Contract active = draftContract(42L, 50L, 10L, 20L);
        active.setStatus(ContractStatus.ACTIVE);

        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(10L, Set.of(AuthenticatedUser.OWNER)));
        when(contractRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(active));
        when(propertyOwnershipChecker.findParties(50L, 10L))
                .thenReturn(Optional.of(new PropertyParties(10L, 11L)));

        assertThatThrownBy(() -> contractService.activate(42L))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verifyNoInteractions(paymentScheduleService);
    }

    @Test
    @DisplayName("Non-owner/non-agent caller gets 403 ForbiddenOperationException")
    void activate_nonOwnerOrAgent_throwsForbidden() {
        Contract draft = draftContract(42L, 50L, 10L, 20L);

        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));
        when(contractRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(draft));
        when(propertyOwnershipChecker.findParties(50L, 20L))
                .thenReturn(Optional.of(new PropertyParties(10L, 11L)));

        assertThatThrownBy(() -> contractService.activate(42L))
                .isInstanceOf(ForbiddenOperationException.class);

        verifyNoInteractions(paymentScheduleService);
    }

    @Test
    @DisplayName("Agent of ANOTHER property gets 403 ForbiddenOperationException")
    void activate_agentOfAnotherProperty_throwsForbidden() {
        Contract draft = draftContract(42L, 50L, 10L, 20L);
        long agentOfAnotherProperty = 88L;

        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(agentOfAnotherProperty, Set.of(AuthenticatedUser.AGENT)));
        when(contractRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(draft));
        // Property 50 belongs to owner 10 and assigned agent 11 (NOT agent 88)
        when(propertyOwnershipChecker.findParties(50L, agentOfAnotherProperty))
                .thenReturn(Optional.of(new PropertyParties(10L, 11L)));

        assertThatThrownBy(() -> contractService.activate(42L))
                .isInstanceOf(ForbiddenOperationException.class);

        verifyNoInteractions(paymentScheduleService);
    }

    @Test
    @DisplayName("Unknown contract ID throws 404 ResourceNotFoundException")
    void activate_unknownContract_throwsNotFound() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(10L, Set.of(AuthenticatedUser.OWNER)));
        when(contractRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contractService.activate(999L))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(paymentScheduleService);
    }

    private static Contract draftContract(Long id, Long propertyId, Long ownerId, Long tenantId) {
        Contract contract = new Contract();
        contract.setId(id);
        contract.setOfferId(100L);
        contract.setPropertyId(propertyId);
        contract.setOwnerId(ownerId);
        contract.setTenantId(tenantId);
        contract.setStartDate(LocalDate.of(2026, 12, 1));
        contract.setEndDate(LocalDate.of(2027, 12, 1));
        contract.setMonthlyRent(new BigDecimal("15000.00"));
        contract.setCurrency(Currency.EGP);
        contract.setStatus(ContractStatus.DRAFT);
        return contract;
    }
}
