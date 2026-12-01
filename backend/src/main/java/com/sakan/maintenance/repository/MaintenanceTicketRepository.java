package com.sakan.maintenance.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sakan.maintenance.domain.MaintenanceTicket;

import jakarta.persistence.LockModeType;

public interface MaintenanceTicketRepository
        extends JpaRepository<MaintenanceTicket, Long>, JpaSpecificationExecutor<MaintenanceTicket> {

    // Serializes concurrent assignment and lifecycle transitions via PostgreSQL FOR UPDATE row lock.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from MaintenanceTicket t where t.id = :id")
    Optional<MaintenanceTicket> findByIdForUpdate(@Param("id") Long id);

    boolean existsByTenantIdAndPropertyId(Long tenantId, Long propertyId);

    boolean existsByAssignedStaffIdAndPropertyId(Long assignedStaffId, Long propertyId);
}
