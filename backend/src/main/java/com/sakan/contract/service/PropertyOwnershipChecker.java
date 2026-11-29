package com.sakan.contract.service;

import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.property.dto.PropertyResponse;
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
            try {
                AuthenticatedUser viewer = new AuthenticatedUser(
                        userId, Set.of(AuthenticatedUser.OWNER, AuthenticatedUser.AGENT));
                PropertyResponse property = propertyService.getById(propertyId, viewer);
                return Optional.of(new PropertyParties(property.ownerId(), property.agentId()));
            } catch (ResourceNotFoundException ex) {
                return Optional.empty();
            }
        }
    }
}
