package com.sakan.lead.dto;

import com.sakan.lead.domain.LeadStatus;

import jakarta.validation.constraints.NotNull;

/** Request payload to transition a lead to a new status (FR-40). */
public record UpdateLeadStatusRequest(@NotNull LeadStatus status) {
}
