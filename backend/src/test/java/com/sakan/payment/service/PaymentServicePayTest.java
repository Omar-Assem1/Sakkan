package com.sakan.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;
import com.sakan.payment.dto.PaymentResponse;
import com.sakan.payment.repository.PaymentRepository;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@ExtendWith(MockitoExtension.class)
class PaymentServicePayTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-15T14:30:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ContractPartyLookup contractPartyLookup;

    @Mock
    private CurrentUserProvider currentUserProvider;

    private List<Object> publishedEvents;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        publishedEvents = new ArrayList<>();
        StatusTransitionService statusTransitionService = new StatusTransitionService(publishedEvents::add);
        paymentService = new PaymentService(
                paymentRepository,
                contractPartyLookup,
                currentUserProvider,
                statusTransitionService,
                FIXED_CLOCK);
    }

    @Test
    @DisplayName("Tenant paying PENDING payment locks row with findByIdForUpdate, sets PAID with clock.instant(), and publishes event")
    void pay_pendingPaymentByTenant_setsPaidWithClockInstantAndLocksRow() {
        Payment payment = samplePayment(7L, 42L, PaymentStatus.PENDING, null);
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));
        when(paymentRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(payment));
        when(contractPartyLookup.findParties(42L)).thenReturn(Optional.of(new ContractParties(10L, 20L)));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = paymentService.pay(7L);

        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(response.paidAt()).isEqualTo(FIXED_NOW);
        verify(paymentRepository).findByIdForUpdate(7L);
        verify(paymentRepository, never()).findById(any());

        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst()).isInstanceOfSatisfying(StatusChangedEvent.class, event -> {
            assertThat(event.entityType()).isEqualTo("Payment");
            assertThat(event.entityId()).isEqualTo("7");
            assertThat(event.previousStatus()).isEqualTo("PENDING");
            assertThat(event.newStatus()).isEqualTo("PAID");
        });
    }

    @Test
    @DisplayName("Owner of the contract can also mark PENDING payment as PAID")
    void pay_pendingPaymentByOwner_setsPaidWithClockInstant() {
        Payment payment = samplePayment(8L, 42L, PaymentStatus.PENDING, null);
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(10L, Set.of(AuthenticatedUser.OWNER)));
        when(paymentRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(payment));
        when(contractPartyLookup.findParties(42L)).thenReturn(Optional.of(new ContractParties(10L, 20L)));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = paymentService.pay(8L);

        assertThat(response.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(response.paidAt()).isEqualTo(FIXED_NOW);
        verify(paymentRepository).findByIdForUpdate(8L);
    }

    @Test
    @DisplayName("Paying an OVERDUE payment transitions it to PAID with paidAt == clock.instant()")
    void pay_overduePayment_transitionsToPaid() {
        Payment payment = samplePayment(9L, 42L, PaymentStatus.OVERDUE, null);
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));
        when(paymentRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(payment));
        when(contractPartyLookup.findParties(42L)).thenReturn(Optional.of(new ContractParties(10L, 20L)));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = paymentService.pay(9L);

        assertThat(response.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(response.paidAt()).isEqualTo(FIXED_NOW);
        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst()).isInstanceOfSatisfying(StatusChangedEvent.class, event -> {
            assertThat(event.previousStatus()).isEqualTo("OVERDUE");
            assertThat(event.newStatus()).isEqualTo("PAID");
        });
    }

    @Test
    @DisplayName("Paying an already PAID payment throws InvalidStatusTransitionException (409) and leaves paidAt unchanged")
    void pay_alreadyPaidPayment_throws409AndLeavesPaidAtUnchanged() {
        Instant originalPaidAt = Instant.parse("2026-12-02T08:00:00Z");
        Payment payment = samplePayment(10L, 42L, PaymentStatus.PAID, originalPaidAt);
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));
        when(paymentRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(payment));
        when(contractPartyLookup.findParties(42L)).thenReturn(Optional.of(new ContractParties(10L, 20L)));

        assertThatThrownBy(() -> paymentService.pay(10L))
                .isInstanceOf(InvalidStatusTransitionException.class);

        assertThat(payment.getPaidAt()).isEqualTo(originalPaidAt);
        verify(paymentRepository, never()).save(any());
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    @DisplayName("Caller who is neither owner nor tenant of the payment's contract gets 403 Forbidden")
    void pay_nonPartyCaller_throwsForbidden() {
        Payment payment = samplePayment(11L, 42L, PaymentStatus.PENDING, null);
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(99L, Set.of(AuthenticatedUser.OWNER)));
        when(paymentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(payment));
        when(contractPartyLookup.findParties(42L)).thenReturn(Optional.of(new ContractParties(10L, 20L)));

        assertThatThrownBy(() -> paymentService.pay(11L))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(paymentRepository, never()).save(any());
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    @DisplayName("Unknown payment ID throws 404 ResourceNotFoundException")
    void pay_unknownPayment_throwsNotFound() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));
        when(paymentRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.pay(999L))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(paymentRepository, never()).save(any());
        assertThat(publishedEvents).isEmpty();
    }

    private static Payment samplePayment(Long id, Long contractId, PaymentStatus status, Instant paidAt) {
        Payment payment = new Payment();
        payment.setId(id);
        payment.setContractId(contractId);
        payment.setPeriodStart(LocalDate.of(2026, 12, 1));
        payment.setPeriodEnd(LocalDate.of(2026, 12, 31));
        payment.setDueDate(LocalDate.of(2026, 12, 1));
        payment.setAmount(new BigDecimal("15000.00"));
        payment.setCurrency(Currency.EGP);
        payment.setStatus(status);
        payment.setPaidAt(paidAt);
        return payment;
    }
}
