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

    boolean isOwnerOrAgent(Long propertyId, Long userId);

    Optional<Long> findOwnerId(Long propertyId, Long userId);

    @Component
    class PropertyServiceOwnershipChecker implements PropertyOwnershipChecker {

        private final PropertyService propertyService;

        public PropertyServiceOwnershipChecker(PropertyService propertyService) {
            this.propertyService = propertyService;
        }

        @Override
        public boolean isOwnerOrAgent(Long propertyId, Long userId) {
            if (propertyId == null || userId == null) {
                return false;
            }
            try {
                AuthenticatedUser viewer = new AuthenticatedUser(
                        userId, Set.of(AuthenticatedUser.OWNER, AuthenticatedUser.AGENT));
                PropertyResponse property = propertyService.getById(propertyId, viewer);
                return userId.equals(property.ownerId()) || userId.equals(property.agentId());
            } catch (ResourceNotFoundException ex) {
                return false;
            }
        }

        @Override
        public Optional<Long> findOwnerId(Long propertyId, Long userId) {
            if (propertyId == null || userId == null) {
                return Optional.empty();
            }
            try {
                AuthenticatedUser viewer = new AuthenticatedUser(
                        userId, Set.of(AuthenticatedUser.OWNER, AuthenticatedUser.AGENT));
                PropertyResponse property = propertyService.getById(propertyId, viewer);
                return Optional.ofNullable(property.ownerId());
            } catch (ResourceNotFoundException ex) {
                return Optional.empty();
            }
        }
    }
}
