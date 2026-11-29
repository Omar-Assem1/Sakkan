package com.sakan.payment.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sakan.payment.domain.Payment;

/** Repository for scheduled rental {@link Payment} installments (FR-32, FR-33, FR-34). */
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByContractIdOrderByPeriodStartAsc(Long contractId);

    boolean existsByContractId(Long contractId);
}
