package com.sakan.contract.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;

import jakarta.persistence.LockModeType;

/** Repository for {@link Contract} records (FR-30, FR-31, FR-32). */
public interface ContractRepository extends JpaRepository<Contract, Long> {

    boolean existsByOfferId(Long offerId);

    Optional<Contract> findByOfferId(Long offerId);

    Optional<Contract> findFirstByTenantIdAndPropertyIdAndStatus(
            Long tenantId, Long propertyId, ContractStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Contract c WHERE c.id = :id")
    Optional<Contract> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT c.id FROM Contract c WHERE c.ownerId = :userId OR c.tenantId = :userId")
    List<Long> findIdsByOwnerIdOrTenantId(@Param("userId") Long userId);

    @Query("SELECT c.id FROM Contract c WHERE c.ownerId = :userId OR c.tenantId = :userId OR c.propertyId IN :propertyIds")
    List<Long> findIdsByUserOrPropertyIds(
            @Param("userId") Long userId, @Param("propertyIds") Collection<Long> propertyIds);

    @Query("SELECT c FROM Contract c WHERE (:status IS NULL OR c.status = :status)")
    Page<Contract> findByOptionalStatus(@Param("status") ContractStatus status, Pageable pageable);

    @Query("SELECT c FROM Contract c WHERE c.tenantId = :tenantId AND (:status IS NULL OR c.status = :status)")
    Page<Contract> findByTenantIdAndOptionalStatus(
            @Param("tenantId") Long tenantId, @Param("status") ContractStatus status, Pageable pageable);

    @Query("SELECT c FROM Contract c WHERE (c.ownerId = :userId OR c.tenantId = :userId) AND (:status IS NULL OR c.status = :status)")
    Page<Contract> findByOwnerOrTenantAndOptionalStatus(
            @Param("userId") Long userId, @Param("status") ContractStatus status, Pageable pageable);

    @Query("""
            SELECT c FROM Contract c
             WHERE (c.ownerId = :userId OR c.tenantId = :userId OR c.propertyId IN :propertyIds)
               AND (:status IS NULL OR c.status = :status)
            """)
    Page<Contract> findByUserOrPropertyIdsAndOptionalStatus(
            @Param("userId") Long userId,
            @Param("propertyIds") Collection<Long> propertyIds,
            @Param("status") ContractStatus status,
            Pageable pageable);
}
