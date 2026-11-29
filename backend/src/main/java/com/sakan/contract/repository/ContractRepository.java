package com.sakan.contract.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;

/** Repository for {@link Contract} records (FR-30, FR-31). */
public interface ContractRepository extends JpaRepository<Contract, Long> {

    boolean existsByOfferId(Long offerId);

    Optional<Contract> findByOfferId(Long offerId);

    Optional<Contract> findFirstByTenantIdAndPropertyIdAndStatus(
            Long tenantId, Long propertyId, ContractStatus status);
}
