package com.sakan.maintenance.service;

import java.util.List;
import java.util.Optional;

public interface PropertyOwnershipLookup {

    record PropertyParties(Long ownerId, Long agentId) {
        public boolean isOwnerOrAgent(Long userId) {
            return userId != null && (userId.equals(ownerId) || userId.equals(agentId));
        }
    }

    Optional<PropertyParties> findOwnership(Long propertyId);

    List<Long> findManagedPropertyIds(Long userId);
}
