package com.sakan.maintenance.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sakan.maintenance.domain.MaintenanceTicket;

public interface MaintenanceTicketRepository extends JpaRepository<MaintenanceTicket, Long> {
}
