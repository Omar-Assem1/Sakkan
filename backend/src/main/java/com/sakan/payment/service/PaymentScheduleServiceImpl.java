package com.sakan.payment.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.payment.domain.Payment;
import com.sakan.payment.repository.PaymentRepository;

/**
 * Default implementation of {@link PaymentScheduleService} that generates monthly installments via
 * {@link PaymentScheduleGenerator} and persists them in one batch.
 */
@Service
public class PaymentScheduleServiceImpl implements PaymentScheduleService {

    private final PaymentScheduleGenerator generator;
    private final PaymentRepository paymentRepository;

    public PaymentScheduleServiceImpl(
            PaymentScheduleGenerator generator,
            PaymentRepository paymentRepository) {
        this.generator = generator;
        this.paymentRepository = paymentRepository;
    }

    @Override
    @Transactional
    public List<Payment> createSchedule(ScheduleCommand command) {
        List<Payment> schedule = generator.generate(command);
        return paymentRepository.saveAll(schedule);
    }
}
