package com.sakan.lead.dto;

import java.time.Instant;

import com.sakan.lead.domain.LeadStatus;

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
