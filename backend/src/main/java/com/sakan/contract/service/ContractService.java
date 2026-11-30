package com.sakan.contract.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.domain.Currency;
import com.sakan.common.exception.ContractConflictException;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.i18n.AcceptLanguageResolver;
import com.sakan.common.i18n.LocalisedCatalogLookup;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.repository.ContractRepository;

/**
 * Business logic for rental contracts (FR-30, FR-31).
 *
 * <p>Enforces date validation, accepted-offer verification, property ownership/agent authorization,
 * and one-contract-per-offer uniqueness before persisting a {@link ContractStatus#DRAFT} contract.
 */
@Service
@Transactional
public class ContractService {

    private static final Logger log = LoggerFactory.getLogger(ContractService.class);
    private static final String ACCEPTED_OFFER_STATUS = "ACCEPTED";

    private final ContractRepository contractRepository;
    private final OfferClient offerClient;
    private final PropertyOwnershipChecker propertyOwnershipChecker;
    private final CurrentUserProvider currentUserProvider;
    private final Clock clock;
    private LocalisedCatalogLookup catalogLookup;

    @Autowired(required = false)
    public void setCatalogLookup(LocalisedCatalogLookup catalogLookup) {
        this.catalogLookup = catalogLookup;
    }

    public ContractService(
            ContractRepository contractRepository,
            OfferClient offerClient,
            PropertyOwnershipChecker propertyOwnershipChecker,
            CurrentUserProvider currentUserProvider,
            Clock clock) {
        this.contractRepository = contractRepository;
        this.offerClient = offerClient;
        this.propertyOwnershipChecker = propertyOwnershipChecker;
        this.currentUserProvider = currentUserProvider;
        this.clock = clock;
    }

    /** Creates a DRAFT contract from an accepted offer on behalf of the currently authenticated user. */
    public ContractResponse createFromOffer(CreateContractRequest request) {
        Long currentUserId = currentUserProvider.require().id();
        return createFromOffer(request, currentUserId);
    }

    /** Creates a DRAFT contract from an accepted offer after enforcing all business and ownership rules. */
    public ContractResponse createFromOffer(CreateContractRequest request, Long currentUserId) {
        validateRequestDates(request);

        OfferSnapshot offer = offerClient.getOfferById(request.offerId());
        if (offer == null) {
            throw new ResourceNotFoundException("Offer " + request.offerId() + " not found");
        }

        PropertyOwnershipChecker.PropertyParties parties =
                propertyOwnershipChecker.findParties(offer.propertyId(), currentUserId).orElse(null);
        if (parties == null || !parties.isOwnerOrAgent(currentUserId)) {
            throw new ForbiddenOperationException(
                    "Only the property owner or assigned agent can create a contract for this offer");
        }

        if (!ACCEPTED_OFFER_STATUS.equalsIgnoreCase(offer.status())) {
            throw new ContractConflictException(
                    "Contract can only be created from an ACCEPTED offer (current status: " + offer.status() + ")");
        }

        if (contractRepository.existsByOfferId(offer.offerId())) {
            throw new ContractConflictException("A contract already exists for offer " + offer.offerId());
        }

        BigDecimal rent = offer.amount();
        if (rent == null || rent.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Offer monthly rent must be greater than zero");
        }

        Currency currency = parseCurrency(offer.currency());

        Contract contract = new Contract();
        contract.setOfferId(offer.offerId());
        contract.setPropertyId(offer.propertyId());
        contract.setOwnerId(parties.ownerId());
        contract.setTenantId(offer.tenantId());
        contract.setStartDate(request.startDate());
        contract.setEndDate(request.endDate());
        contract.setMonthlyRent(rent);
        contract.setCurrency(currency);
        contract.setStatus(ContractStatus.DRAFT);

        Contract saved;
        try {
            saved = contractRepository.saveAndFlush(contract);
        } catch (DataIntegrityViolationException ex) {
            throw new ContractConflictException("A contract already exists for offer " + offer.offerId());
        }
        log.info("Contract {} created in DRAFT from offer {} for property {} by user {}",
                saved.getId(), saved.getOfferId(), saved.getPropertyId(), currentUserId);
        return toLocalisedResponse(saved);
    }

    /** Lookup used by the maintenance module (FR-35) to verify an active lease for a tenant/property. */
    @Transactional(readOnly = true)
    public Optional<ContractResponse> findActiveContract(Long tenantId, Long propertyId) {
        return contractRepository
                .findFirstByTenantIdAndPropertyIdAndStatus(tenantId, propertyId, ContractStatus.ACTIVE)
                .map(this::toLocalisedResponse);
    }

    private ContractResponse toLocalisedResponse(Contract contract) {
        if (catalogLookup == null) {
            return ContractResponse.from(contract);
        }
        boolean arabic = AcceptLanguageResolver.prefersArabicFromCurrentRequest();
        LocalisedCatalogLookup.LocalisedNames names =
                catalogLookup.findNamesForProperty(contract.getPropertyId(), arabic);
        return ContractResponse.from(contract, names.locationName(), names.amenityNames());
    }

    private void validateRequestDates(CreateContractRequest request) {
        if (request == null || request.startDate() == null || request.endDate() == null) {
            throw new IllegalArgumentException("startDate and endDate are required");
        }
        if (request.startDate().isBefore(LocalDate.now(clock))) {
            throw new IllegalArgumentException("startDate must not be in the past");
        }
        if (!request.endDate().isAfter(request.startDate())) {
            throw new IllegalArgumentException("endDate must be after startDate");
        }
    }

    private Currency parseCurrency(String rawCurrency) {
        if (rawCurrency == null || rawCurrency.isBlank()) {
            throw new IllegalArgumentException("Offer currency is required");
        }
        try {
            return Currency.valueOf(rawCurrency.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported currency: " + rawCurrency);
        }
    }
}
