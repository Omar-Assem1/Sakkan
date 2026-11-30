package com.sakan.maintenance.domain;

import java.util.Set;

public enum TicketStatus {
    OPEN,
    ASSIGNED,
    IN_PROGRESS,
    RESOLVED;

    // Single source of truth consumed by StatusTransitions.from(TicketStatus.class, TicketStatus::allowedTargets)
    public Set<TicketStatus> allowedTargets() {
        return switch (this) {
            case OPEN -> Set.of(ASSIGNED);
            case ASSIGNED -> Set.of(IN_PROGRESS);
            case IN_PROGRESS -> Set.of(RESOLVED);
            case RESOLVED -> Set.of();
        };
    }
}
