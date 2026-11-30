package com.sakan.lead.domain;

import java.util.Set;

/** Lifecycle states for a property inquiry lead (FR-40). */
public enum LeadStatus {
    NEW,
    CONTACTED,
    CLOSED;

    public Set<LeadStatus> allowedTargets() {
        return switch (this) {
            case NEW -> Set.of(CONTACTED, CLOSED);
            case CONTACTED -> Set.of(CLOSED);
            case CLOSED -> Set.of();
        };
    }
}
