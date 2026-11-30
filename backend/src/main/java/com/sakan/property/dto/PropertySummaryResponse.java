package com.sakan.property.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.sakan.common.domain.Currency;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;

public record PropertySummaryResponse(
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
        String thumbnailUrl,
        String locationName,
        List<String> amenityNames) {

    public PropertySummaryResponse(
            Long id,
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
            Instant createdAt) {
        this(id, null, null, title, description, purpose, propertyTypeId, locationId, price, currency,
                bedrooms, bathrooms, areaSqm, amenityIds, status, createdAt, null, null, List.of());
    }

    public PropertySummaryResponse(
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
            String thumbnailUrl) {
        this(id, ownerId, agentId, title, description, purpose, propertyTypeId, locationId, price, currency,
                bedrooms, bathrooms, areaSqm, amenityIds, status, createdAt, thumbnailUrl, null, List.of());
    }

    public static PropertySummaryResponse withThumbnailUrl(PropertySummaryResponse base, String thumbnailUrl) {
        return new PropertySummaryResponse(base.id(), base.ownerId(), base.agentId(), base.title(),
                base.description(), base.purpose(), base.propertyTypeId(), base.locationId(), base.price(),
                base.currency(), base.bedrooms(), base.bathrooms(), base.areaSqm(), base.amenityIds(),
                base.status(), base.createdAt(), thumbnailUrl, base.locationName(), base.amenityNames());
    }

    public static PropertySummaryResponse withLocalisation(
            PropertySummaryResponse base, String locationName, List<String> amenityNames) {
        return new PropertySummaryResponse(base.id(), base.ownerId(), base.agentId(), base.title(),
                base.description(), base.purpose(), base.propertyTypeId(), base.locationId(), base.price(),
                base.currency(), base.bedrooms(), base.bathrooms(), base.areaSqm(), base.amenityIds(),
                base.status(), base.createdAt(), base.thumbnailUrl(), locationName,
                amenityNames == null ? List.of() : amenityNames);
    }
}
