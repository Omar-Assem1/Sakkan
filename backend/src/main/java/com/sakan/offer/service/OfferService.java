package com.sakan.offer.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ActiveOfferConflictException;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.i18n.AcceptLanguageResolver;
import com.sakan.common.i18n.LocalisedCatalogLookup;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitions;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.offer.domain.Offer;
import com.sakan.offer.domain.OfferStatus;
import com.sakan.offer.dto.CreateOfferRequest;
import com.sakan.offer.dto.OfferActionRequest;
import com.sakan.offer.dto.OfferResponse;
import com.sakan.offer.repository.OfferRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;

@Service
@Transactional
public class OfferService {

    static final String ACTIVE_OFFER_INDEX = "uq_offer_active_buyer_property";
    private static final Set<OfferStatus> ACTIVE_STATUSES =
            Set.of(OfferStatus.PENDING, OfferStatus.COUNTERED);
    private static final StatusTransitions<OfferStatus> OFFER_TRANSITIONS =
            StatusTransitions.from(OfferStatus.class, OfferStatus::allowedTargets);

    private final OfferRepository offerRepository;
    private final PropertyRepository propertyRepository;
    private final Duration defaultExpiration;
    private final StatusTransitionService statusTransitionService;
    private LocalisedCatalogLookup catalogLookup;

    @Autowired(required = false)
    public void setCatalogLookup(LocalisedCatalogLookup catalogLookup) {
        this.catalogLookup = catalogLookup;
    }

    public OfferService(OfferRepository offerRepository, PropertyRepository propertyRepository,
                        Duration defaultExpiration, StatusTransitionService statusTransitionService) {
        if (defaultExpiration == null || defaultExpiration.isZero() || defaultExpiration.isNegative()) {
            throw new IllegalArgumentException("Default offer expiration must be positive");
        }
        this.offerRepository = offerRepository;
        this.propertyRepository = propertyRepository;
        this.defaultExpiration = defaultExpiration;
        this.statusTransitionService = statusTransitionService;
    }

    public OfferResponse createOffer(CreateOfferRequest request, AuthenticatedUser actor) {
        if (actor == null || !actor.hasRole(AuthenticatedUser.BUYER_TENANT)) {
            throw new ForbiddenOperationException("Only buyers or tenants can submit an offer");
        }

        var property = propertyRepository.findById(request.propertyId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Property " + request.propertyId() + " not found"));
        if (property.getStatus() != PropertyStatus.PUBLISHED) {
            throw new InvalidStatusTransitionException("Offers can only be submitted for published listings");
        }

        Instant now = Instant.now();
        Instant expiresAt = request.expiresAt() == null ? now.plus(defaultExpiration) : request.expiresAt();
        if (!expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("Offer expiry must be in the future");
        }
        if (offerRepository.existsByBuyerIdAndPropertyIdAndStatusInAndArchivedFalse(
                actor.id(), property.getId(), ACTIVE_STATUSES)) {
            throw activeOfferConflict();
        }

        Offer offer = new Offer(property.getId(), actor.id(), request.amount(), request.currency(),
                normalizeMessage(request.message()), expiresAt);
        try {
            // Flush now so a concurrent request violating the partial unique index is translated here.
            return toResponse(offerRepository.saveAndFlush(offer), property);
        } catch (DataIntegrityViolationException ex) {
            if (violatesActiveOfferIndex(ex)) {
                throw activeOfferConflict();
            }
            throw ex;
        }
    }

    public java.util.List<OfferResponse> myOffers(AuthenticatedUser actor) {
        if (actor == null || !(actor.hasRole(AuthenticatedUser.BUYER_TENANT) || actor.canManageListings())) {
            throw new ForbiddenOperationException("Only buyers, owners, or agents can view offers");
        }
        java.util.Map<Long, Offer> results = new java.util.LinkedHashMap<>();
        if (actor.hasRole(AuthenticatedUser.BUYER_TENANT)) {
            offerRepository.findByBuyerIdAndArchivedFalseOrderByCreatedAtDesc(actor.id())
                    .forEach(offer -> results.put(offer.getId(), offer));
        }
        if (actor.canManageListings()) {
            var propertyIds = propertyRepository.findByOwnerIdOrAgentId(actor.id(), actor.id()).stream()
                    .map(com.sakan.property.domain.Property::getId).toList();
            if (!propertyIds.isEmpty()) {
                offerRepository.findByPropertyIdInAndArchivedFalseOrderByCreatedAtDesc(propertyIds)
                        .forEach(offer -> results.put(offer.getId(), offer));
            }
        }
        return results.values().stream().map(this::toOfferActionResponse).toList();
    }

    public OfferResponse counterOffer(Long offerId, OfferActionRequest request, AuthenticatedUser actor) {
        Offer offer = requireOffer(offerId);
        requireManagerForProperty(offer, actor);
        requireStatus(offer, OfferStatus.PENDING);
        if (offer.getExpiresAt() != null && !offer.getExpiresAt().isAfter(Instant.now())) {
            transition(offer, OfferStatus.EXPIRED, actor);
            return toOfferActionResponse(offerRepository.saveAndFlush(offer));
        }
        Instant expiresAt = request.expiresAt() == null ? Instant.now().plus(defaultExpiration) : request.expiresAt();
        if (!expiresAt.isAfter(Instant.now())) throw new IllegalArgumentException("Offer expiry must be in the future");
        offer.setAmount(request.amount());
        offer.setCurrency(request.currency());
        offer.setMessage(normalizeMessage(request.message()));
        offer.setExpiresAt(expiresAt);
        transition(offer, OfferStatus.COUNTERED, actor);
        return toOfferActionResponse(offerRepository.saveAndFlush(offer));
    }

    public OfferResponse acceptOffer(Long offerId, AuthenticatedUser actor) {
        return decideOffer(offerId, actor, OfferStatus.ACCEPTED);
    }

    public OfferResponse rejectOffer(Long offerId, AuthenticatedUser actor) {
        return decideOffer(offerId, actor, OfferStatus.REJECTED);
    }

    /**
     * Read-only lookup by offer id for cross-module consumers (for example {@code contract}).
     */
    @Transactional(readOnly = true)
    public OfferResponse getOfferById(Long offerId) {
        if (offerId == null) {
            throw new ResourceNotFoundException("Offer null not found");
        }
        return toOfferActionResponse(requireOffer(offerId));
    }

    @Scheduled(fixedDelayString = "${app.offer.expiration-check-interval:60000}")
    public void expireOffers() {
        offerRepository.expireOffers(Instant.now());
    }

    private OfferResponse decideOffer(Long offerId, AuthenticatedUser actor, OfferStatus decision) {
        Offer offer = requireOffer(offerId);
        requireStatus(offer, OfferStatus.PENDING, OfferStatus.COUNTERED);
        if (offer.getStatus() == OfferStatus.PENDING) {
            requireManagerForProperty(offer, actor);
        } else if (actor == null || !offer.getBuyerId().equals(actor.id())
                || !actor.hasRole(AuthenticatedUser.BUYER_TENANT)) {
            throw new ForbiddenOperationException("Only the buyer can respond to a counter offer");
        }
        if (offer.getExpiresAt() != null && !offer.getExpiresAt().isAfter(Instant.now())) {
            transition(offer, OfferStatus.EXPIRED, actor);
            offerRepository.saveAndFlush(offer);
            return toOfferActionResponse(offer);
        }
        transition(offer, decision, actor);
        return toOfferActionResponse(offerRepository.saveAndFlush(offer));
    }

    private void transition(Offer offer, OfferStatus target, AuthenticatedUser actor) {
        statusTransitionService.transition("Offer", offer.getId(), offer.getStatus(), target,
                actor == null ? "system" : "user:" + actor.id(), OFFER_TRANSITIONS, offer::setStatus);
    }

    private Offer requireOffer(Long id) {
        return offerRepository.findById(id).filter(o -> !o.isArchived())
                .orElseThrow(() -> new ResourceNotFoundException("Offer " + id + " not found"));
    }

    private void requireManagerForProperty(Offer offer, AuthenticatedUser actor) {
        if (actor == null || !actor.canManageListings() || propertyRepository.findById(offer.getPropertyId())
                .filter(p -> actor.id().equals(p.getOwnerId()) || actor.id().equals(p.getAgentId())).isEmpty()) {
            throw new ForbiddenOperationException("Only the listing owner or assigned agent can manage this offer");
        }
    }

    private void requireStatus(Offer offer, OfferStatus... allowed) {
        if (java.util.Arrays.stream(allowed).noneMatch(s -> s == offer.getStatus())) {
            throw new InvalidStatusTransitionException("This offer can no longer be changed");
        }
    }

    private boolean violatesActiveOfferIndex(DataIntegrityViolationException ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof ConstraintViolationException violation
                    && ACTIVE_OFFER_INDEX.equals(violation.getConstraintName())) {
                return true;
            }
            cause = cause.getCause();
        }
        return ex.getMostSpecificCause() != null
                && ex.getMostSpecificCause().getMessage() != null
                && ex.getMostSpecificCause().getMessage().contains(ACTIVE_OFFER_INDEX);
    }

    private ActiveOfferConflictException activeOfferConflict() {
        return new ActiveOfferConflictException(
                "You already have an active offer for this listing");
    }

    private String normalizeMessage(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        return message.strip();
    }

    private OfferResponse toResponse(Offer offer, Property property) {
        String locationName = null;
        List<String> amenityNames = List.of();
        if (catalogLookup != null && property != null) {
            boolean arabic = AcceptLanguageResolver.prefersArabicFromCurrentRequest();
            locationName = catalogLookup.findLocationName(property.getLocationId(), arabic);
            amenityNames = property.getAmenityIds() != null && !property.getAmenityIds().isEmpty()
                    ? catalogLookup.findAmenityNames(property.getAmenityIds(), arabic)
                    : List.of();
        }
        return new OfferResponse(offer.getId(), offer.getPropertyId(), offer.getBuyerId(),
                offer.getAmount(), offer.getCurrency(), offer.getMessage(), offer.getStatus(),
                offer.getExpiresAt(), offer.getCreatedAt(), offer.getUpdatedAt(),
                locationName, amenityNames);
    }

    /** Maps offers created by the offer-action endpoints without requiring property lookup data. */
    private OfferResponse toOfferActionResponse(Offer offer) {
        return new OfferResponse(offer.getId(), offer.getPropertyId(), offer.getBuyerId(),
                offer.getAmount(), offer.getCurrency(), offer.getMessage(), offer.getStatus(),
                offer.getExpiresAt(), offer.getCreatedAt(), offer.getUpdatedAt());
    }
}
