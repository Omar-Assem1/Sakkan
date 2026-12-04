package com.sakan.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.domain.Currency;
import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;
import com.sakan.payment.repository.PaymentRepository;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@ExtendWith(MockitoExtension.class)
class PaymentOverdueServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-15T02:00:00Z");
    private static final LocalDate TODAY_UTC = LocalDate.of(2026, 12, 15);
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Mock
    private PaymentRepository paymentRepository;

    private PaymentOverdueService overdueService;

    @BeforeEach
    void setUp() {
        overdueService = new PaymentOverdueService(paymentRepository, FIXED_CLOCK);
    }

    @Test
    @DisplayName("Marks PENDING payments due before UTC today as OVERDUE, keeps due-today PENDING and old PAID untouched")
    void markOverduePayments_updatesOnlyPendingStrictlyBeforeTodayUtc() {
        Payment dueYesterday = payment(1L, TODAY_UTC.minusDays(1), PaymentStatus.PENDING, null);
        Payment dueLastMonth = payment(2L, TODAY_UTC.minusMonths(1), PaymentStatus.PENDING, null);
        Payment dueToday = payment(3L, TODAY_UTC, PaymentStatus.PENDING, null);
        Payment paidOld = payment(4L, TODAY_UTC.minusMonths(2), PaymentStatus.PAID, Instant.parse("2026-10-16T10:00:00Z"));
        List<Payment> store = List.of(dueYesterday, dueLastMonth, dueToday, paidOld);

        when(paymentRepository.markOverdueBefore(any(LocalDate.class), any(Instant.class)))
                .thenAnswer(inv -> {
                    LocalDate cutoff = inv.getArgument(0);
                    Instant now = inv.getArgument(1);
                    int updated = 0;
                    for (Payment p : store) {
                        if (p.getStatus() == PaymentStatus.PENDING && p.getDueDate().isBefore(cutoff)) {
                            p.setStatus(PaymentStatus.OVERDUE);
                            p.setUpdatedAt(now);
                            updated++;
                        }
                    }
                    return updated;
                });

        int updated = overdueService.markOverduePayments();

        assertThat(updated).isEqualTo(2);
        verify(paymentRepository, times(1)).markOverdueBefore(TODAY_UTC, FIXED_NOW);
        assertThat(dueYesterday.getStatus()).isEqualTo(PaymentStatus.OVERDUE);
        assertThat(dueYesterday.getUpdatedAt()).isEqualTo(FIXED_NOW);
        assertThat(dueLastMonth.getStatus()).isEqualTo(PaymentStatus.OVERDUE);
        assertThat(dueToday.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(paidOld.getStatus()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    @DisplayName("Running markOverduePayments twice is idempotent: returns N then 0")
    void markOverduePayments_runTwice_returnsNThenZero() {
        when(paymentRepository.markOverdueBefore(TODAY_UTC, FIXED_NOW))
                .thenReturn(3)
                .thenReturn(0);

        int firstRun = overdueService.markOverduePayments();
        int secondRun = overdueService.markOverduePayments();

        assertThat(firstRun).isEqualTo(3);
        assertThat(secondRun).isZero();
        verify(paymentRepository, times(2)).markOverdueBefore(TODAY_UTC, FIXED_NOW);
    }

    @Test
    @DisplayName("Computes today in UTC from injected Clock even near day boundary")
    void markOverduePayments_usesUtcClockDate() {
        // 2026-12-15T23:30:00Z is still Dec 15 in UTC (would be Dec 16 in UTC+2 Cairo)
        Instant lateUtc = Instant.parse("2026-12-15T23:30:00Z");
        PaymentOverdueService utcService = new PaymentOverdueService(
                paymentRepository, Clock.fixed(lateUtc, ZoneOffset.UTC));
        when(paymentRepository.markOverdueBefore(LocalDate.of(2026, 12, 15), lateUtc)).thenReturn(1);

        int updated = utcService.markOverduePayments();

        assertThat(updated).isEqualTo(1);
        verify(paymentRepository).markOverdueBefore(LocalDate.of(2026, 12, 15), lateUtc);
    }

    private static Payment payment(Long id, LocalDate dueDate, PaymentStatus status, Instant paidAt) {
        Payment payment = new Payment();
        payment.setId(id);
        payment.setContractId(42L);
        payment.setPeriodStart(dueDate);
        payment.setPeriodEnd(dueDate.plusMonths(1).minusDays(1));
        payment.setDueDate(dueDate);
        payment.setAmount(new BigDecimal("15000.00"));
        payment.setCurrency(Currency.EGP);
        payment.setStatus(status);
        payment.setPaidAt(paidAt);
        return payment;
    }
}
