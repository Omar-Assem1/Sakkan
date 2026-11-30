package com.sakan.maintenance.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sakan.maintenance.domain.MaintenanceTicketHistory;

public interface MaintenanceTicketHistoryRepository extends JpaRepository<MaintenanceTicketHistory, Long> {

    List<MaintenanceTicketHistory> findByTicketIdOrderByOccurredAtDescIdDesc(Long ticketId);
}
