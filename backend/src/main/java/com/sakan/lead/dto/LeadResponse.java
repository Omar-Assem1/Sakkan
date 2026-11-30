package com.sakan.lead.dto;

import java.time.Instant;

import com.sakan.lead.domain.LeadStatus;

/** Inbox item view for a property lead returned to the listing owner or assigned agent. */
public record LeadResponse(
        Long id,
        Long propertyId,
        String propertyTitle,
        Long userId,
        String userName,
        String userEmail,
        String userPhone,
        LeadStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
