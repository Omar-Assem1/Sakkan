package com.sakan.contract;

import com.sakan.common.exception.ContractConflictException;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.contract.service.ContractService;
import com.sakan.contract.service.OfferClient;
import com.sakan.contract.service.OfferSnapshot;
import com.sakan.contract.service.PropertyOwnershipChecker;
import com.sakan.contract.service.PropertyOwnershipChecker.PropertyParties;
import com.sakan.payment.service.PaymentScheduleService;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@RegressionTest
@UnitTest
@ExtendWith(MockitoExtension.class)
class ContractServiceTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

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

    private ContractService contractService;

    @BeforeEach
    void setUp() {
        StatusTransitionService statusTransitionService = new StatusTransitionService(event -> {});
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
    void shouldCreateDraftContractFromAcceptedOffer_withBothPartiesAndBigDecimalRent() {
        Long currentUserId = 10L;
        LocalDate start = TODAY; // 2026-12-01 (today on fixed clock -> accepted)
        LocalDate end = start.plusMonths(12);
        CreateContractRequest request = new CreateContractRequest(100L, start, end);

        OfferSnapshot acceptedOffer = new OfferSnapshot(
                100L, 50L, 20L, new BigDecimal("15000.00"), "EGP", "ACCEPTED"
        );

        when(offerClient.getOfferById(100L)).thenReturn(acceptedOffer);
        when(propertyOwnershipChecker.findParties(50L, currentUserId))
                .thenReturn(Optional.of(new PropertyParties(currentUserId, null)));
        when(contractRepository.existsByOfferId(100L)).thenReturn(false);
        when(contractRepository.saveAndFlush(any(Contract.class))).thenAnswer(inv -> inv.getArgument(0));

        ContractResponse response = contractService.createFromOffer(request, currentUserId);

        assertThat(response.status()).isEqualTo(ContractStatus.DRAFT);
        assertThat(response.ownerId()).isEqualTo(currentUserId);
        assertThat(response.tenantId()).isEqualTo(20L);
        assertThat(response.monthlyRent()).isEqualByComparingTo(new BigDecimal("15000.00"));
        assertThat(response.currency()).isEqualTo("EGP");
    }

    @Test
    void shouldRecordPropertyOwnerId_whenAgentCreatesContract() {
        Long propertyOwnerId = 10L;
        Long agentId = 11L;
        LocalDate start = TODAY.plusDays(1);
        LocalDate end = start.plusMonths(12);
        CreateContractRequest request = new CreateContractRequest(101L, start, end);

        OfferSnapshot acceptedOffer = new OfferSnapshot(
                101L, 50L, 20L, new BigDecimal("18000.00"), "EGP", "ACCEPTED"
        );

        when(offerClient.getOfferById(101L)).thenReturn(acceptedOffer);
        when(propertyOwnershipChecker.findParties(50L, agentId))
                .thenReturn(Optional.of(new PropertyParties(propertyOwnerId, agentId)));
        when(contractRepository.existsByOfferId(101L)).thenReturn(false);
        when(contractRepository.saveAndFlush(any(Contract.class))).thenAnswer(inv -> inv.getArgument(0));

        ContractResponse response = contractService.createFromOffer(request, agentId);

        assertThat(response.ownerId()).isEqualTo(propertyOwnerId);
        assertThat(response.ownerId()).isNotEqualTo(agentId);
        assertThat(response.tenantId()).isEqualTo(20L);
    }

    @Test
    void shouldRejectContract_whenOfferIsNotAccepted() {
        LocalDate start = TODAY.plusDays(1);
        CreateContractRequest request = new CreateContractRequest(100L, start, start.plusMonths(6));

        OfferSnapshot pendingOffer = new OfferSnapshot(
                100L, 50L, 20L, new BigDecimal("15000.00"), "EGP", "PENDING"
        );
        when(offerClient.getOfferById(100L)).thenReturn(pendingOffer);
        when(propertyOwnershipChecker.findParties(50L, 10L))
                .thenReturn(Optional.of(new PropertyParties(10L, null)));

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(ContractConflictException.class);
    }

    @Test
    void shouldThrowForbiddenBeforeConflict_whenNonOwnerCallsOnNonAcceptedOffer() {
        LocalDate start = TODAY.plusDays(1);
        CreateContractRequest request = new CreateContractRequest(100L, start, start.plusMonths(6));

        OfferSnapshot pendingOffer = new OfferSnapshot(
                100L, 50L, 20L, new BigDecimal("15000.00"), "EGP", "PENDING"
        );
        when(offerClient.getOfferById(100L)).thenReturn(pendingOffer);
        when(propertyOwnershipChecker.findParties(50L, 999L))
                .thenReturn(Optional.of(new PropertyParties(10L, 11L)));

        assertThatThrownBy(() -> contractService.createFromOffer(request, 999L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void shouldRejectContract_whenOfferAlreadyHasContract() {
        LocalDate start = TODAY.plusDays(1);
        CreateContractRequest request = new CreateContractRequest(100L, start, start.plusMonths(6));

        OfferSnapshot acceptedOffer = new OfferSnapshot(
                100L, 50L, 20L, new BigDecimal("15000.00"), "EGP", "ACCEPTED"
        );
        when(offerClient.getOfferById(100L)).thenReturn(acceptedOffer);
        when(propertyOwnershipChecker.findParties(50L, 10L))
                .thenReturn(Optional.of(new PropertyParties(10L, null)));
        when(contractRepository.existsByOfferId(100L)).thenReturn(true);

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(ContractConflictException.class);
    }

    @Test
    void shouldThrowContractConflict_whenDuplicateOfferHitsUniqueConstraintUnderRace() {
        LocalDate start = TODAY.plusDays(1);
        CreateContractRequest request = new CreateContractRequest(100L, start, start.plusMonths(6));

        OfferSnapshot acceptedOffer = new OfferSnapshot(
                100L, 50L, 20L, new BigDecimal("15000.00"), "EGP", "ACCEPTED"
        );
        when(offerClient.getOfferById(100L)).thenReturn(acceptedOffer);
        when(propertyOwnershipChecker.findParties(50L, 10L))
                .thenReturn(Optional.of(new PropertyParties(10L, null)));
        when(contractRepository.existsByOfferId(100L)).thenReturn(false);
        when(contractRepository.saveAndFlush(any(Contract.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key uq_contract_offer_id"));

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(ContractConflictException.class);
    }

    @Test
    void shouldRejectContract_whenEndDateIsNotAfterStartDate() {
        LocalDate start = TODAY.plusDays(5);
        CreateContractRequest request = new CreateContractRequest(100L, start, start);

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectContract_whenStartDateIsInThePast() {
        LocalDate yesterday = LocalDate.of(2026, 11, 30); // before fixed clock 2026-12-01
        CreateContractRequest request = new CreateContractRequest(100L, yesterday, yesterday.plusMonths(6));

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldThrowForbidden_whenCallerIsNotOwnerOrAgentOfAcceptedOfferProperty() {
        LocalDate start = TODAY.plusDays(1);
        CreateContractRequest request = new CreateContractRequest(100L, start, start.plusMonths(6));

        OfferSnapshot acceptedOffer = new OfferSnapshot(
                100L, 50L, 20L, new BigDecimal("15000.00"), "EGP", "ACCEPTED"
        );
        when(offerClient.getOfferById(100L)).thenReturn(acceptedOffer);
        when(propertyOwnershipChecker.findParties(50L, 999L))
                .thenReturn(Optional.of(new PropertyParties(10L, 11L)));

        assertThatThrownBy(() -> contractService.createFromOffer(request, 999L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void shouldThrowNotFound_whenOfferDoesNotExist() {
        LocalDate start = TODAY.plusDays(1);
        CreateContractRequest request = new CreateContractRequest(999L, start, start.plusMonths(6));

        when(offerClient.getOfferById(999L)).thenReturn(null);

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldThrowBadRequest_whenOfferCurrencyIsUnsupported() {
        LocalDate start = TODAY.plusDays(1);
        CreateContractRequest request = new CreateContractRequest(100L, start, start.plusMonths(6));

        OfferSnapshot eurOffer = new OfferSnapshot(
                100L, 50L, 20L, new BigDecimal("15000.00"), "EUR", "ACCEPTED"
        );
        when(offerClient.getOfferById(100L)).thenReturn(eurOffer);
        when(propertyOwnershipChecker.findParties(50L, 10L))
                .thenReturn(Optional.of(new PropertyParties(10L, null)));
        when(contractRepository.existsByOfferId(100L)).thenReturn(false);

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldThrowBadRequest_whenOfferRentIsNullOrZero() {
        LocalDate start = TODAY.plusDays(1);
        CreateContractRequest request = new CreateContractRequest(100L, start, start.plusMonths(6));

        OfferSnapshot nullRentOffer = new OfferSnapshot(100L, 50L, 20L, null, "EGP", "ACCEPTED");
        when(offerClient.getOfferById(100L)).thenReturn(nullRentOffer);
        when(propertyOwnershipChecker.findParties(50L, 10L))
                .thenReturn(Optional.of(new PropertyParties(10L, null)));
        when(contractRepository.existsByOfferId(100L)).thenReturn(false);

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(IllegalArgumentException.class);

        OfferSnapshot zeroRentOffer = new OfferSnapshot(100L, 50L, 20L, BigDecimal.ZERO, "EGP", "ACCEPTED");
        when(offerClient.getOfferById(100L)).thenReturn(zeroRentOffer);

        assertThatThrownBy(() -> contractService.createFromOffer(request, 10L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}