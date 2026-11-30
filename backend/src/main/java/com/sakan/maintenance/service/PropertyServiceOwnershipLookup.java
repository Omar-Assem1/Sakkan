package com.sakan.maintenance.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

// Micro-Slice 2a stub: registered as @Component so ApplicationContext boots for ITs; wired to PropertyService in 2b.
@Component
public class PropertyServiceOwnershipLookup implements PropertyOwnershipLookup {

    @Override
    public Optional<PropertyParties> findOwnership(Long propertyId) {
        throw new UnsupportedOperationException("Implemented in Micro-Slice 2b");
    }
}
