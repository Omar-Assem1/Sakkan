package com.sakan.maintenance.domain;

import java.util.Map;
import java.util.Set;

import com.sakan.common.statemachine.StatusTransitions;

public final class TicketStatusTransitions {

    // ASSIGNED -> ASSIGNED permits reassigning a ticket to a different staff member before work starts.
    private static final StatusTransitions<TicketStatus> RULES = StatusTransitions.of(Map.of(
            TicketStatus.OPEN, Set.of(TicketStatus.ASSIGNED),
            TicketStatus.ASSIGNED, Set.of(TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS),
            TicketStatus.IN_PROGRESS, Set.of(TicketStatus.RESOLVED),
            TicketStatus.RESOLVED, Set.of()));

    private TicketStatusTransitions() {
    }

    public static StatusTransitions<TicketStatus> rules() {
        return RULES;
    }
}
