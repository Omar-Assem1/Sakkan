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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "maintenance_ticket")
public class MaintenanceTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "property_id", nullable = false, updatable = false)
    private Long propertyId;

    @Column(name = "contract_id", nullable = false, updatable = false)
    private Long contractId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private Long tenantId;

    @Column(name = "assigned_staff_id")
    private Long assignedStaffId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 32)
    private TicketCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 16)
    private TicketPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TicketStatus status = TicketStatus.OPEN;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "preferred_visit_time", length = 200)
    private String preferredVisitTime;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MaintenanceTicket() {
    }

    public static MaintenanceTicket open(
            Long propertyId,
            Long contractId,
            Long tenantId,
            TicketCategory category,
            TicketPriority priority,
            String title,
            String description,
            String preferredVisitTime,
            Instant now) {
        MaintenanceTicket ticket = new MaintenanceTicket();
        ticket.propertyId = propertyId;
        ticket.contractId = contractId;
        ticket.tenantId = tenantId;
        ticket.assignedStaffId = null;
        ticket.category = category;
        ticket.priority = priority;
        ticket.status = TicketStatus.OPEN;
        ticket.title = title != null ? title.trim() : null;
        ticket.description = description != null ? description.trim() : null;
        ticket.preferredVisitTime = normalizeOptionalText(preferredVisitTime);
        ticket.createdAt = now;
        ticket.updatedAt = now;
        return ticket;
    }

    public void assignTo(Long staffId, Instant updatedAt) {
        this.assignedStaffId = Objects.requireNonNull(staffId, "staffId must not be null");
        this.status = TicketStatus.ASSIGNED;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void startWork(Instant updatedAt) {
        this.status = TicketStatus.IN_PROGRESS;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void resolve(Instant updatedAt) {
        this.status = TicketStatus.RESOLVED;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (status == null) {
            status = TicketStatus.OPEN;
        }
    }

    @PreUpdate
    void onUpdate() {
        // Preserve explicit Clock-stamped timestamps applied by domain transition methods.
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPropertyId() {
        return propertyId;
    }

    public void setPropertyId(Long propertyId) {
        this.propertyId = propertyId;
    }

    public Long getContractId() {
        return contractId;
    }

    public void setContractId(Long contractId) {
        this.contractId = contractId;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public Long getAssignedStaffId() {
        return assignedStaffId;
    }

    public void setAssignedStaffId(Long assignedStaffId) {
        this.assignedStaffId = assignedStaffId;
    }

    public TicketCategory getCategory() {
        return category;
    }

    public void setCategory(TicketCategory category) {
        this.category = category;
    }

    public TicketPriority getPriority() {
        return priority;
    }

    public void setPriority(TicketPriority priority) {
        this.priority = priority;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title != null ? title.trim() : null;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description != null ? description.trim() : null;
    }

    public String getPreferredVisitTime() {
        return preferredVisitTime;
    }

    public void setPreferredVisitTime(String preferredVisitTime) {
        this.preferredVisitTime = normalizeOptionalText(preferredVisitTime);
    }

    private static String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
