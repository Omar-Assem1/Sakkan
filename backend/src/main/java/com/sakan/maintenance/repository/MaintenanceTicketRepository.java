package com.sakan.maintenance.repository;

import com.sakan.maintenance.domain.MaintenanceTicket;

// Micro-Slice 1a compile stub: does not extend JpaRepository yet so Spring Data JPA skips proxy
// registration while MaintenanceTicket is still a non-@Entity POJO before Micro-Slice 1b.
public interface MaintenanceTicketRepository {

    MaintenanceTicket save(MaintenanceTicket ticket);
}
