package com.sakan.payment.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;

/**
 * Pure schedule calculator for monthly rental installments (FR-32, SCRUM-166).
 *
 * <ul>
 *   <li>Full months: {@code n = ChronoUnit.MONTHS.between(startDate, endDate)}.</li>
 *   <li>Any leftover days ({@code startDate.plusMonths(n).isBefore(endDate)}) add one full-rent
 *       installment (no proration) whose {@code periodEnd} is capped at {@code endDate}.</li>
 *   <li>Each {@code periodStart} is anchored at {@code startDate.plusMonths(i)} so month-end dates
 *       (e.g., {@code 31 Jan -> 28 Feb -> 31 Mar -> 30 Apr}) never drift.</li>
 * </ul>
 */
@Component
public class PaymentScheduleGenerator {

    public List<Payment> generate(ScheduleCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        LocalDate startDate = command.startDate();
        LocalDate endDate = command.endDate();

        long fullMonths = ChronoUnit.MONTHS.between(startDate, endDate);
        long totalPayments = startDate.plusMonths(fullMonths).isBefore(endDate)
                ? fullMonths + 1
                : fullMonths;

        List<Payment> schedule = new ArrayList<>(Math.toIntExact(totalPayments));
        for (long i = 0; i < totalPayments; i++) {
            LocalDate periodStart = startDate.plusMonths(i);
            LocalDate rawEnd = startDate.plusMonths(i + 1).minusDays(1);
            LocalDate periodEnd = rawEnd.isBefore(endDate) ? rawEnd : endDate;

            Payment payment = new Payment();
            payment.setContractId(command.contractId());
            payment.setPeriodStart(periodStart);
            payment.setPeriodEnd(periodEnd);
            payment.setDueDate(periodStart);
            payment.setAmount(command.monthlyRent());
            payment.setCurrency(command.currency());
            payment.setStatus(PaymentStatus.PENDING);
            payment.setPaidAt(null);
            schedule.add(payment);
        }

        return List.copyOf(schedule);
    }
}
