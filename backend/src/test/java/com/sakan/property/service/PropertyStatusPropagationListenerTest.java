package com.sakan.property.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.event.StatusChangedEvent;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.offer.domain.Offer;
import com.sakan.offer.repository.OfferRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class PropertyStatusPropagationListenerTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-03T10:00:00Z");
    private static final long OFFER_ID = 71L;
    private static final long CONTRACT_ID = 82L;
    private static final long PROPERTY_ID = 93L;

    @Mock private OfferRepository offerRepository;
    @Mock private ContractRepository contractRepository;
    @Mock private PropertyRepository propertyRepository;

    private PropertyStatusPropagationListener listener;
    private Property property;

    @BeforeEach
    void setUp() {
        listener = new PropertyStatusPropagationListener(offerRepository, contractRepository,
                propertyRepository, new StatusTransitionService(event -> { }));
        property = new Property() {
            @Override
            public Long getId() {
                return PROPERTY_ID;
            }
        };
        property.setStatus(PropertyStatus.PUBLISHED);
    }

    @Test
    void acceptedSaleOffer_marksListingSold() {
        Offer offer = offer();
        Property saleListing = property(PropertyPurpose.SALE);
        when(offerRepository.findById(OFFER_ID)).thenReturn(Optional.of(offer));
        when(propertyRepository.findByIdForUpdate(PROPERTY_ID)).thenReturn(Optional.of(saleListing));

        listener.onStatusChanged(event("Offer", OFFER_ID, "PENDING", "ACCEPTED"));

        assertThat(saleListing.getStatus()).isEqualTo(PropertyStatus.SOLD);
        verify(propertyRepository).save(saleListing);
    }

    @Test
    void acceptedRentalOffer_doesNotMarkListingSold() {
        when(offerRepository.findById(OFFER_ID)).thenReturn(Optional.of(offer()));
        when(propertyRepository.findByIdForUpdate(PROPERTY_ID)).thenReturn(Optional.of(property(PropertyPurpose.RENT)));

        listener.onStatusChanged(event("Offer", OFFER_ID, "PENDING", "ACCEPTED"));

        verify(propertyRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void activatedContract_marksListingRented() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setPropertyId(PROPERTY_ID);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(propertyRepository.findByIdForUpdate(PROPERTY_ID)).thenReturn(Optional.of(property));

        listener.onStatusChanged(event("Contract", CONTRACT_ID, "DRAFT", "ACTIVE"));

        assertThat(property.getStatus()).isEqualTo(PropertyStatus.RENTED);
        verify(propertyRepository).save(property);
    }

    @Test
    void irrelevantTransition_isIgnored() {
        listener.onStatusChanged(event("Offer", OFFER_ID, "PENDING", "REJECTED"));

        verifyNoInteractions(offerRepository, contractRepository, propertyRepository);
    }

    @Test
    void contractDraftEvent_isIgnored() {
        listener.onStatusChanged(event("Contract", CONTRACT_ID, "DRAFT", "DRAFT"));

        verifyNoInteractions(offerRepository, contractRepository, propertyRepository);
    }

    @Test
    void alreadyPropagatedStatus_isIdempotent() {
        when(offerRepository.findById(OFFER_ID)).thenReturn(Optional.of(offer()));
        Property soldListing = property(PropertyPurpose.SALE);
        soldListing.setStatus(PropertyStatus.SOLD);
        when(propertyRepository.findByIdForUpdate(PROPERTY_ID)).thenReturn(Optional.of(soldListing));

        listener.onStatusChanged(event("Offer", OFFER_ID, "PENDING", "ACCEPTED"));

        verify(propertyRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    private static StatusChangedEvent event(String entityType, long id, String previous, String target) {
        return new StatusChangedEvent(entityType, String.valueOf(id), previous, target, "user:44", OCCURRED_AT);
    }

    private static Offer offer() {
        return new Offer(PROPERTY_ID, 22L, new BigDecimal("100000"),
                com.sakan.common.domain.Currency.EGP, null, Instant.parse("2026-12-10T10:00:00Z"));
    }

    private Property property(PropertyPurpose purpose) {
        Property listing = new Property() {
            @Override
            public Long getId() {
                return PROPERTY_ID;
            }
        };
        listing.setPurpose(purpose);
        listing.setStatus(PropertyStatus.PUBLISHED);
        return listing;
    }
}
