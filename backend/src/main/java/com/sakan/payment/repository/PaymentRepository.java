package com.sakan.payment.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;

import jakarta.persistence.LockModeType;

/** Repository for scheduled rental {@link Payment} installments (FR-32, FR-33, FR-34). */
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByContractIdOrderByPeriodStartAsc(Long contractId);

    boolean existsByContractId(Long contractId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Payment p
               SET p.status = com.sakan.payment.domain.PaymentStatus.OVERDUE,
                   p.updatedAt = :now
             WHERE p.status = com.sakan.payment.domain.PaymentStatus.PENDING
               AND p.dueDate < :today
            """)
    int markOverdueBefore(@Param("today") LocalDate today, @Param("now") Instant now);

    @Query("""
            SELECT p FROM Payment p
             WHERE p.contractId IN :contractIds
               AND (:status IS NULL OR p.status = :status)
               AND (cast(:fromDate as date) IS NULL OR p.dueDate >= :fromDate)
               AND (cast(:toDate as date) IS NULL OR p.dueDate <= :toDate)
            """)
    Page<Payment> findScopedHistory(
            @Param("contractIds") Collection<Long> contractIds,
            @Param("status") PaymentStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);

    @Query("""
            SELECT p FROM Payment p
             WHERE (:contractId IS NULL OR p.contractId = :contractId)
               AND (:status IS NULL OR p.status = :status)
               AND (cast(:fromDate as date) IS NULL OR p.dueDate >= :fromDate)
               AND (cast(:toDate as date) IS NULL OR p.dueDate <= :toDate)
            """)
    Page<Payment> findAdminHistory(
            @Param("contractId") Long contractId,
            @Param("status") PaymentStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);
}
