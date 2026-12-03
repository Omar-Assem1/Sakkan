package com.sakan.offer.domain;

import java.util.Set;

/** Lifecycle states shared by offer submission and the follow-up negotiation stories. */
public enum OfferStatus {
    PENDING,
    COUNTERED,
    ACCEPTED,
    REJECTED,
    EXPIRED;

    /** Allowed lifecycle transitions. Terminal decisions cannot be reopened. */
    public Set<OfferStatus> allowedTargets() {
        return switch (this) {
            case PENDING -> Set.of(COUNTERED, ACCEPTED, REJECTED, EXPIRED);
            case COUNTERED -> Set.of(ACCEPTED, REJECTED, EXPIRED);
            case ACCEPTED, REJECTED, EXPIRED -> Set.of();
        };
    }
}
