package com.sakan.maintenance.domain;

import java.time.Instant;
import java.util.Objects;

// Micro-Slice 3a POJO compile stub: JPA @Entity/@Table mappings land in Micro-Slice 3b alongside V36.
public class MaintenanceTicketHistory {

    private Long id;
    private Long ticketId;
    private TicketStatus previousStatus;
    private TicketStatus newStatus;
    private Long assignedStaffId;
    private String changedBy;
    private Instant occurredAt;

    protected MaintenanceTicketHistory() {
    }

    public static MaintenanceTicketHistory record(
            Long ticketId,
            TicketStatus previousStatus,
            TicketStatus newStatus,
            Long assignedStaffId,
            String changedBy,
            Instant occurredAt) {
        MaintenanceTicketHistory entry = new MaintenanceTicketHistory();
        entry.ticketId = Objects.requireNonNull(ticketId, "ticketId must not be null");
        entry.previousStatus = previousStatus;
        entry.newStatus = Objects.requireNonNull(newStatus, "newStatus must not be null");
        entry.assignedStaffId = assignedStaffId;
        entry.changedBy = Objects.requireNonNull(changedBy, "changedBy must not be null");
        entry.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        return entry;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public TicketStatus getPreviousStatus() {
        return previousStatus;
    }

    public TicketStatus getNewStatus() {
        return newStatus;
    }

    public Long getAssignedStaffId() {
        return assignedStaffId;
    }

    public String getChangedBy() {
        return changedBy;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
