package com.sakan.property.service;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.event.StatusChangedEvent;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.common.statemachine.StatusTransitions;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.offer.repository.OfferRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;

/** Propagates accepted offers and activated rental contracts to their listing status. */
@Component
public class PropertyStatusPropagationListener {

    private static final String OFFER = "Offer";
    private static final String CONTRACT = "Contract";
    private static final String ACCEPTED = "ACCEPTED";
    private static final String ACTIVE = "ACTIVE";

    private static final StatusTransitions<PropertyStatus> PROPERTY_TRANSITIONS =
            StatusTransitions.from(PropertyStatus.class, PropertyStatus::allowedTargets);

    private final OfferRepository offerRepository;
    private final ContractRepository contractRepository;
    private final PropertyRepository propertyRepository;
    private final StatusTransitionService statusTransitionService;

    public PropertyStatusPropagationListener(
            OfferRepository offerRepository,
            ContractRepository contractRepository,
            PropertyRepository propertyRepository,
            StatusTransitionService statusTransitionService) {
        this.offerRepository = offerRepository;
        this.contractRepository = contractRepository;
        this.propertyRepository = propertyRepository;
        this.statusTransitionService = statusTransitionService;
    }

    @EventListener
    @Transactional
    public void onStatusChanged(StatusChangedEvent event) {
        if (event == null || event.newStatus() == null) {
            return;
        }

        if (OFFER.equals(event.entityType()) && ACCEPTED.equals(event.newStatus())) {
            propagateAcceptedOffer(event);
        } else if (CONTRACT.equals(event.entityType()) && ACTIVE.equals(event.newStatus())) {
            propagateActivatedContract(event);
        }
    }

    private void propagateAcceptedOffer(StatusChangedEvent event) {
        Long offerId = Long.valueOf(event.entityId());
        var offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer " + offerId + " not found"));
        Property property = findProperty(offer.getPropertyId());
        if (property.getPurpose() == PropertyPurpose.SALE) {
            transition(property, PropertyStatus.SOLD, event.actor());
        }
    }

    private void propagateActivatedContract(StatusChangedEvent event) {
        Long contractId = Long.valueOf(event.entityId());
        var contract = contractRepository.findById(contractId)
                .orElseThrow(() -> new ResourceNotFoundException("Contract " + contractId + " not found"));
        transition(findProperty(contract.getPropertyId()), PropertyStatus.RENTED, event.actor());
    }

    private Property findProperty(Long propertyId) {
        return propertyRepository.findByIdForUpdate(propertyId)
                .orElseThrow(() -> new ResourceNotFoundException("Property " + propertyId + " not found"));
    }

    private void transition(Property property, PropertyStatus target, String actor) {
        if (property.getStatus() == target) {
            return;
        }
        statusTransitionService.transition(
                "Property",
                property.getId(),
                property.getStatus(),
                target,
                actor,
                PROPERTY_TRANSITIONS,
                property::setStatus);
        propertyRepository.save(property);
    }
}
