package com.sakan.payment.service;

import java.util.List;

import com.sakan.payment.domain.Payment;

/**
 * Cross-module service boundary exposed by {@code com.sakan.payment} for creating a contract's
 * monthly payment schedule inside an active transaction.
 */
public interface PaymentScheduleService {

    List<Payment> createSchedule(ScheduleCommand command);
}
