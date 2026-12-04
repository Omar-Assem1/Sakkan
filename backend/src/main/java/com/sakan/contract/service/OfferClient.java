package com.sakan.contract.service;

import org.springframework.stereotype.Component;

import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.offer.dto.OfferResponse;
import com.sakan.offer.service.OfferService;

/**
 * Boundary interface for reading offer details from the {@code offer} module.
 *
 * <p>Talks to the {@code offer} module strictly through {@link OfferService} (never
 * {@code OfferRepository}) to respect modular monolith boundaries.
 */
public interface OfferClient {

    OfferSnapshot getOfferById(Long offerId);

    @Component
    class OfferServiceClient implements OfferClient {

        private final OfferService offerService;

        public OfferServiceClient(OfferService offerService) {
            this.offerService = offerService;
        }

        @Override
        public OfferSnapshot getOfferById(Long offerId) {
            if (offerId == null) {
                throw new ResourceNotFoundException("Offer null not found");
            }
            OfferResponse offer = offerService.getOfferById(offerId);
            return new OfferSnapshot(
                    offer.id(),
                    offer.propertyId(),
                    offer.buyerId(),
                    offer.amount(),
                    offer.currency() != null ? offer.currency().name() : null,
                    offer.status() != null ? offer.status().name() : null);
        }
    }
}
