package com.sakan.lead.dto;

import com.sakan.lead.domain.LeadStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateLeadStatusRequest(@NotNull LeadStatus status) {
}
