package com.sakan.offer.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.domain.Currency;
import com.sakan.offer.domain.Offer;
import com.sakan.offer.domain.OfferStatus;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.user.domain.AuthProvider;
import com.sakan.user.domain.User;
import com.sakan.user.repository.UserRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.tags.RegressionTest;

@Transactional
@RegressionTest
class OfferRepositoryIT extends AbstractIntegrationTest {

    @Autowired private OfferRepository offerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PropertyRepository propertyRepository;
    @Autowired private JdbcTemplate jdbc;

    private Long buyerId;
    private Long propertyId;

    @BeforeEach
    void createBuyerAndPublishedProperty() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        User buyer = userRepository.saveAndFlush(User.builder()
                .username("offerbuyer" + suffix.substring(0, 12))
                .email("offerbuyer" + suffix + "@example.test")
                .authProvider(AuthProvider.LOCAL)
                .seededAdmin(false)
                .enabled(true)
                .roles(new HashSet<>())
                .build());
        buyerId = buyer.getId();

        Long typeId = jdbc.queryForObject(
                "INSERT INTO property_type (name_en, name_ar) VALUES (?, ?) RETURNING id",
                Long.class, "Offer type " + suffix, "نوع " + suffix);
        Long locationId = jdbc.queryForObject(
                "INSERT INTO location (location_type, name_en, name_ar) VALUES ('GOVERNORATE', ?, ?) RETURNING id",
                Long.class, "Offer location " + suffix, "موقع " + suffix);

        Property property = new Property();
        property.setOwnerId(buyerId);
        property.setTitle("Offer integration property");
        property.setPurpose(PropertyPurpose.SALE);
        property.setPropertyTypeId(typeId);
        property.setLocationId(locationId);
        property.setPrice(new BigDecimal("500000.00"));
        property.setCurrency(Currency.EGP);
        property.setBedrooms(2);
        property.setBathrooms(1);
        property.setAreaSqm(new BigDecimal("90.00"));
        property.setStatus(PropertyStatus.PUBLISHED);
        propertyId = propertyRepository.saveAndFlush(property).getId();
    }

    @Test
    void databaseRejectsSecondActiveOfferForSameBuyerAndListing() {
        offerRepository.saveAndFlush(newOffer());

        assertThrows(DataIntegrityViolationException.class,
                () -> offerRepository.saveAndFlush(newOffer()));
    }

    @Test
    void partialUniqueIndexAllowsNewOfferAfterPriorOfferIsNoLongerActive() {
        Offer first = offerRepository.saveAndFlush(newOffer());
        first.setStatus(OfferStatus.REJECTED);
        offerRepository.saveAndFlush(first);

        Offer second = offerRepository.saveAndFlush(newOffer());

        assertEquals(OfferStatus.PENDING, second.getStatus());
        assertEquals(2, jdbc.queryForObject(
                "SELECT count(*) FROM offer WHERE buyer_id = ? AND property_id = ?",
                Integer.class, buyerId, propertyId));
    }

    private Offer newOffer() {
        return new Offer(propertyId, buyerId, new BigDecimal("125000.00"), Currency.EGP,
                "Integration test", Instant.now().plusSeconds(604800));
    }
}
