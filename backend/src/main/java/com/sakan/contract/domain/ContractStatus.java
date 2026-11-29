package com.sakan.contract.domain;

import java.util.Set;

/** Lifecycle states of a rental contract (FR-30, FR-31, FR-32). */
public enum ContractStatus {
    DRAFT,
    ACTIVE,
    COMPLETED,
    TERMINATED;

    public Set<ContractStatus> allowedTargets() {
        return switch (this) {
            case DRAFT -> Set.of(ACTIVE, TERMINATED);
            case ACTIVE -> Set.of(COMPLETED, TERMINATED);
            case COMPLETED, TERMINATED -> Set.of();
        };
    }

    public boolean canTransitionTo(ContractStatus target) {
        return allowedTargets().contains(target);
    }
}
