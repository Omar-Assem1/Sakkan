package com.sakan.contract.service;

import org.springframework.stereotype.Component;

import com.sakan.common.exception.ResourceNotFoundException;

/**
 * Temporary boundary interface for reading offer details from the offer module.
 *
 * <p>// TODO(SCRUM-136): replace with merged OfferService once M6 merges the offer module.
 */
public interface OfferClient {

    OfferSnapshot getOfferById(Long offerId);

    /**
     * Temporary stub bean so the Spring context boots before SCRUM-136 is merged.
     *
     * <p>// TODO(SCRUM-136): replace with merged OfferService implementation.
     */
    @Component
    class StubOfferClient implements OfferClient {
        @Override
        public OfferSnapshot getOfferById(Long offerId) {
            throw new ResourceNotFoundException(
                    "Offer " + offerId + " not found (OfferService integration pending SCRUM-136)");
        }
    }
}
