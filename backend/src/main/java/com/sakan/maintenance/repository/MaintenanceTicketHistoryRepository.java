package com.sakan.maintenance.repository;

import java.util.List;

import com.sakan.maintenance.domain.MaintenanceTicketHistory;

// Micro-Slice 3a compile stub: extends JpaRepository in Micro-Slice 3b once V36 and @Entity are added.
public interface MaintenanceTicketHistoryRepository {

    MaintenanceTicketHistory save(MaintenanceTicketHistory history);

    List<MaintenanceTicketHistory> findByTicketIdOrderByOccurredAtDescIdDesc(Long ticketId);
}
