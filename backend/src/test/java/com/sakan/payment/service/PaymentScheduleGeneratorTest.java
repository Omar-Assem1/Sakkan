package com.sakan.payment.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sakan.common.domain.Currency;
import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
class PaymentScheduleGeneratorTest {

    private final PaymentScheduleGenerator generator = new PaymentScheduleGenerator();

    @Test
    @DisplayName("12-month contract yields 12 payments whose amounts equal monthlyRent and sum to 12 * rent")
    void generate_twelveMonthContract_yieldsTwelvePaymentsWithExactRentAndSum() {
        BigDecimal rent = new BigDecimal("15000.00");
        ScheduleCommand command = new ScheduleCommand(
                42L,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 12, 1),
                rent,
                Currency.EGP);

        List<Payment> payments = generator.generate(command);

        assertThat(payments).hasSize(12);
        for (Payment payment : payments) {
            assertThat(payment.getAmount().compareTo(rent)).isZero();
        }

        BigDecimal total = payments.stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expectedTotal = rent.multiply(BigDecimal.valueOf(12));
        assertThat(total.compareTo(expectedTotal)).isZero();
    }

    @Test
    @DisplayName("Month-end start 2026-01-31 produces due dates 31 Jan, 28 Feb, 31 Mar, 30 Apr without drift")
    void generate_monthEndStartDate_doesNotDriftAcrossShortMonths() {
        ScheduleCommand command = new ScheduleCommand(
                42L,
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 5, 31),
                new BigDecimal("12000.00"),
                Currency.EGP);

        List<Payment> payments = generator.generate(command);

        assertThat(payments).hasSize(4);
        assertThat(payments)
                .extracting(Payment::getPeriodStart)
                .containsExactly(
                        LocalDate.of(2026, 1, 31),
                        LocalDate.of(2026, 2, 28),
                        LocalDate.of(2026, 3, 31),
                        LocalDate.of(2026, 4, 30));
        assertThat(payments)
                .extracting(Payment::getDueDate)
                .containsExactly(
                        LocalDate.of(2026, 1, 31),
                        LocalDate.of(2026, 2, 28),
                        LocalDate.of(2026, 3, 31),
                        LocalDate.of(2026, 4, 30));
    }

    @Test
    @DisplayName("Partial last month (2026-01-15 to 2026-03-20) yields 3 full-rent payments with last periodEnd == endDate")
    void generate_partialLastMonth_addsFullRentInstallmentCappedAtEndDate() {
        BigDecimal rent = new BigDecimal("10000.00");
        LocalDate startDate = LocalDate.of(2026, 1, 15);
        LocalDate endDate = LocalDate.of(2026, 3, 20);

        ScheduleCommand command = new ScheduleCommand(42L, startDate, endDate, rent, Currency.EGP);

        List<Payment> payments = generator.generate(command);

        assertThat(payments).hasSize(3);
        assertThat(payments.get(0).getPeriodStart()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(payments.get(0).getPeriodEnd()).isEqualTo(LocalDate.of(2026, 2, 14));

        assertThat(payments.get(1).getPeriodStart()).isEqualTo(LocalDate.of(2026, 2, 15));
        assertThat(payments.get(1).getPeriodEnd()).isEqualTo(LocalDate.of(2026, 3, 14));

        assertThat(payments.get(2).getPeriodStart()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(payments.get(2).getPeriodEnd()).isEqualTo(endDate);
        assertThat(payments.get(2).getAmount().compareTo(rent)).isZero();
    }

    @Test
    @DisplayName("Every generated payment starts PENDING with contract currency, contractId, and paidAt == null")
    void generate_allPaymentsPendingWithContractCurrencyAndNullPaidAt() {
        ScheduleCommand command = new ScheduleCommand(
                99L,
                LocalDate.of(2026, 6, 1),
                LocalDate.of(2026, 9, 1),
                new BigDecimal("850.00"),
                Currency.USD);

        List<Payment> payments = generator.generate(command);

        assertThat(payments).hasSize(3);
        assertThat(payments).allSatisfy(payment -> {
            assertThat(payment.getContractId()).isEqualTo(99L);
            assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
            assertThat(payment.getCurrency()).isEqualTo(Currency.USD);
            assertThat(payment.getPaidAt()).isNull();
        });
    }
}
