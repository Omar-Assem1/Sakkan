package com.sakan.contract.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sakan.property.service.PropertyService;

/**
 * Checks whether a user is the owner or assigned agent of a given property and resolves the
 * property's actual owner ID.
 *
 * <p>Talks to the {@code property} module strictly through {@link PropertyService} (never
 * {@code PropertyRepository}) to respect modular monolith boundaries.
 */
public interface PropertyOwnershipChecker {

    record PropertyParties(Long ownerId, Long agentId) {
        public boolean isOwnerOrAgent(Long userId) {
            return userId != null && (userId.equals(ownerId) || userId.equals(agentId));
        }
    }

    Optional<PropertyParties> findParties(Long propertyId, Long userId);

    default List<Long> findManagedPropertyIds(Long userId) {
        return List.of();
    }

    @Component
    class PropertyServiceOwnershipChecker implements PropertyOwnershipChecker {

        private final PropertyService propertyService;

        public PropertyServiceOwnershipChecker(PropertyService propertyService) {
            this.propertyService = propertyService;
        }

        @Override
        public Optional<PropertyParties> findParties(Long propertyId, Long userId) {
            if (propertyId == null || userId == null) {
                return Optional.empty();
            }
            return propertyService.findOwnership(propertyId)
                    .map(o -> new PropertyParties(o.ownerId(), o.agentId()));
        }

        @Override
        public List<Long> findManagedPropertyIds(Long userId) {
            if (userId == null) {
                return List.of();
            }
            List<Long> ids = propertyService.findManagedPropertyIds(userId);
            return ids == null ? List.of() : ids;
        }
    }
}
