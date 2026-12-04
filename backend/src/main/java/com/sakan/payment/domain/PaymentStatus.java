package com.sakan.payment.domain;

import java.util.Set;

/** Lifecycle states of a scheduled rental payment installment (FR-32, FR-33, FR-34). */
public enum PaymentStatus {
    PENDING,
    PAID,
    OVERDUE;

    public Set<PaymentStatus> allowedTargets() {
        return switch (this) {
            case PENDING -> Set.of(PAID, OVERDUE);
            case OVERDUE -> Set.of(PAID);
            case PAID -> Set.of();
        };
    }

    public boolean canTransitionTo(PaymentStatus target) {
        return allowedTargets().contains(target);
    }
}
