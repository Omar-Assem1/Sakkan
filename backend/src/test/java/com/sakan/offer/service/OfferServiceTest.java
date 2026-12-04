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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.sakan.common.domain.Currency;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ActiveOfferConflictException;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.offer.domain.Offer;
import com.sakan.offer.domain.OfferStatus;
import com.sakan.offer.dto.CreateOfferRequest;
import com.sakan.offer.dto.OfferActionRequest;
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
        service = new OfferService(offerRepository, propertyRepository, Duration.ofDays(7),
                new StatusTransitionService(event -> { }));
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

    @ParameterizedTest
    @EnumSource(value = PropertyStatus.class, names = {"RENTED", "SOLD"})
    void createOffer_rejectsRentedOrSoldListing(PropertyStatus status) {
        givenPublishedProperty();
        property.setStatus(status);

        assertThrows(InvalidStatusTransitionException.class,
                () -> service.createOffer(request(null, null), BUYER));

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

    @Test
    void ownerCanCounterPendingOfferAndBuyerCanAcceptCounter() {
        property.setOwnerId(30L);
        AuthenticatedUser owner = new AuthenticatedUser(30L, java.util.Set.of(AuthenticatedUser.OWNER));
        Offer offer = offer(OfferStatus.PENDING);
        when(offerRepository.findById(55L)).thenReturn(Optional.of(offer));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var counter = service.counterOffer(55L, new OfferActionRequest(new BigDecimal("140000.00"),
                Currency.USD, "Counter", null), owner);
        assertEquals(OfferStatus.COUNTERED, counter.status());
        assertEquals(new BigDecimal("140000.00"), counter.amount());
        assertEquals(Currency.USD, counter.currency());

        var accepted = service.acceptOffer(55L, BUYER);
        assertEquals(OfferStatus.ACCEPTED, accepted.status());
    }

    @Test
    void buyerCanRejectCounterOffer() {
        Offer offer = offer(OfferStatus.COUNTERED);
        when(offerRepository.findById(55L)).thenReturn(Optional.of(offer));
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var rejected = service.rejectOffer(55L, BUYER);

        assertEquals(OfferStatus.REJECTED, rejected.status());
    }

    @Test
    void listingManagerCanRejectPendingOffer() {
        Offer offer = offer(OfferStatus.PENDING);
        property.setOwnerId(30L);
        AuthenticatedUser owner = new AuthenticatedUser(30L, java.util.Set.of(AuthenticatedUser.OWNER));
        when(offerRepository.findById(55L)).thenReturn(Optional.of(offer));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var rejected = service.rejectOffer(55L, owner);

        assertEquals(OfferStatus.REJECTED, rejected.status());
    }

    @Test
    void terminalOfferCannotBeChangedAgain() {
        Offer offer = offer(OfferStatus.ACCEPTED);
        when(offerRepository.findById(55L)).thenReturn(Optional.of(offer));

        assertThrows(InvalidStatusTransitionException.class, () -> service.rejectOffer(55L, BUYER));
        verify(offerRepository, never()).saveAndFlush(any(Offer.class));
    }

    @Test
    void buyerCannotCounterAndUnrelatedOwnerCannotAccept() {
        Offer offer = offer(OfferStatus.PENDING);
        when(offerRepository.findById(55L)).thenReturn(Optional.of(offer));
        AuthenticatedUser owner = new AuthenticatedUser(30L, java.util.Set.of(AuthenticatedUser.OWNER));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));

        assertThrows(ForbiddenOperationException.class, () -> service.counterOffer(55L,
                new OfferActionRequest(new BigDecimal("140000.00"), Currency.EGP, null, null), BUYER));
        assertThrows(ForbiddenOperationException.class, () -> service.acceptOffer(55L, owner));
        verify(offerRepository, never()).saveAndFlush(any(Offer.class));
    }

    @Test
    void buyerCannotAcceptOwnPendingOffer() {
        Offer offer = offer(OfferStatus.PENDING);
        when(offerRepository.findById(55L)).thenReturn(Optional.of(offer));
        assertThrows(ForbiddenOperationException.class, () -> service.acceptOffer(55L, BUYER));
        verify(offerRepository, never()).saveAndFlush(any(Offer.class));
    }

    private static CreateOfferRequest request(Instant expiry, String message) {
        return new CreateOfferRequest(10L, new BigDecimal("125000.00"), Currency.EGP, message, expiry);
    }

    private static Offer offer(OfferStatus status) {
        Offer offer = new Offer(10L, 20L, new BigDecimal("125000.00"), Currency.EGP,
                "Interested", Instant.now().plusSeconds(86400));
        offer.setStatus(status);
        try {
            var id = Offer.class.getDeclaredField("id");
            id.setAccessible(true);
            id.set(offer, 55L);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
        return offer;
    }

    private void givenPublishedProperty() {
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
    }
}
