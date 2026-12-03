package com.sakan.payment.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.payment.repository.PaymentRepository;

/**
 * Marks past-due {@code PENDING} rental payments as {@code OVERDUE} in a single idempotent bulk
 * update (FR-33, NFR-08, SCRUM-171).
 *
 * <p>"Today" and {@code updatedAt} are computed strictly in UTC via the injected {@link Clock}.
 * Installments due today remain {@code PENDING}; only rows with {@code dueDate < today (UTC)} are
 * transitioned. Per-row {@code StatusChangedEvent} events are intentionally not published for this
 * bulk update.
 */
@Service
public class PaymentOverdueService {

    private final PaymentRepository paymentRepository;
    private final Clock clock;

    public PaymentOverdueService(PaymentRepository paymentRepository, Clock clock) {
        this.paymentRepository = paymentRepository;
        this.clock = clock;
    }

    @Transactional
    public int markOverduePayments() {
        LocalDate todayUtc = LocalDate.now(clock);
        Instant nowUtc = clock.instant();
        return paymentRepository.markOverdueBefore(todayUtc, nowUtc);
    }
}
