package com.sakan.maintenance.domain;

import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "maintenance_ticket_history")
public class MaintenanceTicketHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false, updatable = false)
    private Long ticketId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 16, updatable = false)
    private TicketStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 16, updatable = false)
    private TicketStatus newStatus;

    @Column(name = "assigned_staff_id", updatable = false)
    private Long assignedStaffId;

    @Column(name = "changed_by", nullable = false, length = 100, updatable = false)
    private String changedBy;

    @Column(name = "occurred_at", nullable = false, updatable = false)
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
