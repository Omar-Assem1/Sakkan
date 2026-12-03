package com.sakan.maintenance.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sakan.property.service.PropertyService;

// Cross-module boundary: queries PropertyService, never PropertyRepository.
@Component
public class PropertyServiceOwnershipLookup implements PropertyOwnershipLookup {

    private final PropertyService propertyService;

    public PropertyServiceOwnershipLookup(PropertyService propertyService) {
        this.propertyService = propertyService;
    }

    @Override
    public Optional<PropertyParties> findOwnership(Long propertyId) {
        if (propertyId == null) {
            return Optional.empty();
        }
        return propertyService.findOwnership(propertyId)
                .map(ownership -> new PropertyParties(ownership.ownerId(), ownership.agentId()));
    }

    @Override
    public List<Long> findManagedPropertyIds(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return propertyService.findManagedPropertyIds(userId);
    }
}
