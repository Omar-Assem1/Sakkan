package com.sakan.payment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Thin scheduled trigger for {@link PaymentOverdueService#markOverduePayments()} (SCRUM-171).
 *
 * <p>Uses the existing {@code @EnableScheduling} on {@code SakanApplication} and delegates to
 * {@link PaymentOverdueService} through its Spring proxy so {@code @Transactional} always applies.
 */
@Component
public class PaymentOverdueJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentOverdueJob.class);

    private final PaymentOverdueService paymentOverdueService;

    public PaymentOverdueJob(PaymentOverdueService paymentOverdueService) {
        this.paymentOverdueService = paymentOverdueService;
    }

    @Scheduled(cron = "${sakan.payments.overdue-cron:0 0 2 * * *}", zone = "UTC")
    public void run() {
        int updated = paymentOverdueService.markOverduePayments();
        log.info("Overdue payment job completed: {} payment(s) marked OVERDUE", updated);
    }
}
