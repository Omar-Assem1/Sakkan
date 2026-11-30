package com.sakan.property.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.sakan.common.domain.Currency;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;

public record PropertyResponse(
        Long id,
        Long ownerId,
        Long agentId,
        String title,
        String description,
        PropertyPurpose purpose,
        Long propertyTypeId,
        Long locationId,
        BigDecimal price,
        Currency currency,
        int bedrooms,
        int bathrooms,
        BigDecimal areaSqm,
        Set<Long> amenityIds,
        PropertyStatus status,
        Instant createdAt,
        Instant updatedAt,
        String thumbnailUrl,
        String locationName,
        List<String> amenityNames,
        List<PropertyImageResponse> images,
        String contactPhone) {

    public PropertyResponse(
            Long id,
            Long ownerId,
            Long agentId,
            String title,
            String description,
            PropertyPurpose purpose,
            Long propertyTypeId,
            Long locationId,
            BigDecimal price,
            Currency currency,
            int bedrooms,
            int bathrooms,
            BigDecimal areaSqm,
            Set<Long> amenityIds,
            PropertyStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this(id, ownerId, agentId, title, description, purpose, propertyTypeId, locationId,
                price, currency, bedrooms, bathrooms, areaSqm, amenityIds, status, createdAt, updatedAt,
                null, null, List.of(), List.of(), null);
    }

    public PropertyResponse(
            Long id,
            Long ownerId,
            Long agentId,
            String title,
            String description,
            PropertyPurpose purpose,
            Long propertyTypeId,
            Long locationId,
            BigDecimal price,
            Currency currency,
            int bedrooms,
            int bathrooms,
            BigDecimal areaSqm,
            Set<Long> amenityIds,
            PropertyStatus status,
            Instant createdAt,
            Instant updatedAt,
            String thumbnailUrl) {
        this(id, ownerId, agentId, title, description, purpose, propertyTypeId, locationId,
                price, currency, bedrooms, bathrooms, areaSqm, amenityIds, status, createdAt, updatedAt,
                thumbnailUrl, null, List.of(), List.of(), null);
    }

    public PropertyResponse(
            Long id,
            Long ownerId,
            Long agentId,
            String title,
            String description,
            PropertyPurpose purpose,
            Long propertyTypeId,
            Long locationId,
            BigDecimal price,
            Currency currency,
            int bedrooms,
            int bathrooms,
            BigDecimal areaSqm,
            Set<Long> amenityIds,
            PropertyStatus status,
            Instant createdAt,
            Instant updatedAt,
            String thumbnailUrl,
            String locationName,
            List<String> amenityNames) {
        this(id, ownerId, agentId, title, description, purpose, propertyTypeId, locationId,
                price, currency, bedrooms, bathrooms, areaSqm, amenityIds, status, createdAt, updatedAt,
                thumbnailUrl, locationName, amenityNames, List.of(), null);
    }

    public static PropertyResponse withThumbnailUrl(PropertyResponse base, String thumbnailUrl) {
        return new PropertyResponse(base.id(), base.ownerId(), base.agentId(), base.title(), base.description(),
                base.purpose(), base.propertyTypeId(), base.locationId(), base.price(), base.currency(),
                base.bedrooms(), base.bathrooms(), base.areaSqm(), base.amenityIds(), base.status(),
                base.createdAt(), base.updatedAt(), thumbnailUrl, base.locationName(), base.amenityNames(),
                base.images(), base.contactPhone());
    }

    public static PropertyResponse withLocalisation(
            PropertyResponse base, String locationName, List<String> amenityNames) {
        return new PropertyResponse(base.id(), base.ownerId(), base.agentId(), base.title(), base.description(),
                base.purpose(), base.propertyTypeId(), base.locationId(), base.price(), base.currency(),
                base.bedrooms(), base.bathrooms(), base.areaSqm(), base.amenityIds(), base.status(),
                base.createdAt(), base.updatedAt(), base.thumbnailUrl(), locationName,
                amenityNames == null ? List.of() : amenityNames, base.images(), base.contactPhone());
    }

    public static PropertyResponse withDetails(
            PropertyResponse base, List<PropertyImageResponse> images, String contactPhone) {
        return new PropertyResponse(base.id(), base.ownerId(), base.agentId(), base.title(), base.description(),
                base.purpose(), base.propertyTypeId(), base.locationId(), base.price(), base.currency(),
                base.bedrooms(), base.bathrooms(), base.areaSqm(), base.amenityIds(), base.status(),
                base.createdAt(), base.updatedAt(), base.thumbnailUrl(), base.locationName(),
                base.amenityNames(), images == null ? List.of() : images, contactPhone);
    }
}
