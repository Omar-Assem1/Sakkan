package com.sakan.offer.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.sakan.common.domain.Currency;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ActiveOfferConflictException;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.offer.domain.Offer;
import com.sakan.offer.domain.OfferStatus;
import com.sakan.offer.dto.CreateOfferRequest;
import com.sakan.offer.repository.OfferRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class OfferServiceTest {

    private static final AuthenticatedUser BUYER =
            new AuthenticatedUser(20L, java.util.Set.of(AuthenticatedUser.BUYER_TENANT));

    @Mock private OfferRepository offerRepository;
    @Mock private PropertyRepository propertyRepository;

    private OfferService service;
    private Property property;

    @BeforeEach
    void setUp() {
        service = new OfferService(offerRepository, propertyRepository, Duration.ofDays(7));
        // The entity id is generated in persistence; service uses the requested property id.
        property = new Property() {
            @Override
            public Long getId() { return 10L; }
        };
        property.setStatus(PropertyStatus.PUBLISHED);
    }

    @Test
    void createOffer_persistsPendingOfferForAuthenticatedBuyer() {
        givenPublishedProperty();
        when(offerRepository.existsByBuyerIdAndPropertyIdAndStatusInAndArchivedFalse(
                eq(20L), eq(10L), any())).thenReturn(false);
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.createOffer(request(null, "  Interested in the property  "), BUYER);

        assertEquals(10L, response.propertyId());
        assertEquals(20L, response.buyerId());
        assertEquals(new BigDecimal("125000.00"), response.amount());
        assertEquals(Currency.EGP, response.currency());
        assertEquals("Interested in the property", response.message());
        assertEquals(OfferStatus.PENDING, response.status());
        assertTrue(response.expiresAt().isAfter(Instant.now().plus(Duration.ofDays(6))));
    }

    @Test
    void createOffer_rejectsNonBuyerBeforeLoadingProperty() {
        AuthenticatedUser owner = new AuthenticatedUser(20L, java.util.Set.of(AuthenticatedUser.OWNER));

        assertThrows(ForbiddenOperationException.class,
                () -> service.createOffer(request(null, null), owner));

        verify(propertyRepository, never()).findById(any());
        verify(offerRepository, never()).saveAndFlush(any());
    }

    @Test
    void createOffer_rejectsUnpublishedListing() {
        givenPublishedProperty();
        property.setStatus(PropertyStatus.DRAFT);

        assertThrows(InvalidStatusTransitionException.class,
                () -> service.createOffer(request(null, null), BUYER));

        verify(offerRepository, never()).existsByBuyerIdAndPropertyIdAndStatusInAndArchivedFalse(
                any(), any(), any());
        verify(offerRepository, never()).saveAndFlush(any());
    }

    @Test
    void createOffer_rejectsExistingActiveOffer() {
        givenPublishedProperty();
        when(offerRepository.existsByBuyerIdAndPropertyIdAndStatusInAndArchivedFalse(
                eq(20L), eq(10L), any())).thenReturn(true);

        assertThrows(ActiveOfferConflictException.class,
                () -> service.createOffer(request(null, null), BUYER));

        verify(offerRepository, never()).saveAndFlush(any());
    }

    @Test
    void createOffer_mapsDatabaseRaceToActiveOfferConflict() {
        givenPublishedProperty();
        when(offerRepository.existsByBuyerIdAndPropertyIdAndStatusInAndArchivedFalse(
                eq(20L), eq(10L), any())).thenReturn(false);
        ConstraintViolationException violation =
                new ConstraintViolationException("unique", null, OfferService.ACTIVE_OFFER_INDEX);
        when(offerRepository.saveAndFlush(any(Offer.class)))
                .thenThrow(new DataIntegrityViolationException("constraint", violation));

        assertThrows(ActiveOfferConflictException.class,
                () -> service.createOffer(request(null, null), BUYER));
    }

    @Test
    void createOffer_rejectsPastRequestedExpiry() {
        givenPublishedProperty();
        CreateOfferRequest request = new CreateOfferRequest(10L, new BigDecimal("125000.00"),
                Currency.EGP, null, Instant.now().minusSeconds(1));

        assertThrows(IllegalArgumentException.class, () -> service.createOffer(request, BUYER));
        verify(offerRepository, never()).saveAndFlush(any());
    }

    private static CreateOfferRequest request(Instant expiry, String message) {
        return new CreateOfferRequest(10L, new BigDecimal("125000.00"), Currency.EGP, message, expiry);
    }

    private void givenPublishedProperty() {
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
    }
}
