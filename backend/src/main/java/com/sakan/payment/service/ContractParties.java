package com.sakan.payment.service;

/**
 * Minimal contract-party snapshot returned by {@link ContractPartyLookup} so the {@code payment}
 * module enforces ownership checks without importing {@code com.sakan.contract.*}.
 */
public record ContractParties(Long ownerId, Long tenantId) {

    public boolean isOwnerOrTenant(Long userId) {
        return userId != null && (userId.equals(ownerId) || userId.equals(tenantId));
    }
}
