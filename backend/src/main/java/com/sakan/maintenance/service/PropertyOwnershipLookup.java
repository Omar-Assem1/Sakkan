package com.sakan.maintenance.service;

import java.util.Optional;

// Local port decoupling maintenance from concrete PropertyService; implemented in Micro-Slice 2b.
public interface PropertyOwnershipLookup {

    record PropertyParties(Long ownerId, Long agentId) {
        public boolean isOwnerOrAgent(Long userId) {
            return userId != null && (userId.equals(ownerId) || userId.equals(agentId));
        }
    }

    Optional<PropertyParties> findOwnership(Long propertyId);
}
