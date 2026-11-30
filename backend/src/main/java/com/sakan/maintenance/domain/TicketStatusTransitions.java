package com.sakan.maintenance.domain;

import java.util.Map;
import java.util.Set;

import com.sakan.common.statemachine.StatusTransitions;

public final class TicketStatusTransitions {

    // Micro-Slice 2b enables assignment/reassignment only; IN_PROGRESS and RESOLVED transitions land in 2c.
    private static final StatusTransitions<TicketStatus> RULES = StatusTransitions.of(Map.of(
            TicketStatus.OPEN, Set.of(TicketStatus.ASSIGNED),
            TicketStatus.ASSIGNED, Set.of(TicketStatus.ASSIGNED),
            TicketStatus.IN_PROGRESS, Set.of(),
            TicketStatus.RESOLVED, Set.of()));

    private TicketStatusTransitions() {
    }

    public static StatusTransitions<TicketStatus> rules() {
        return RULES;
    }
}
