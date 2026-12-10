package com.sakan.contract.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.domain.Currency;
import com.sakan.common.exception.ContractConflictException;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.i18n.AcceptLanguageResolver;
import com.sakan.common.i18n.LocalisedCatalogLookup;
import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.common.statemachine.StatusTransitions;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.payment.service.PaymentScheduleService;
import com.sakan.payment.service.ScheduleCommand;

/**
 * Business logic for rental contracts (FR-30, FR-31, FR-32).
 *
 * <p>Enforces date validation, accepted-offer verification, property ownership/agent authorization,
 * one-contract-per-offer uniqueness, and atomic contract activation with payment schedule creation.
 */
@Service
@Transactional
public class ContractService {

    private static final Logger log = LoggerFactory.getLogger(ContractService.class);
    private static final String ACCEPTED_OFFER_STATUS = "ACCEPTED";
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
    private static final Sort NEWEST_FIRST =
            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
    private static final StatusTransitions<ContractStatus> CONTRACT_TRANSITIONS =
            StatusTransitions.from(ContractStatus.class, ContractStatus::allowedTargets);

    private final ContractRepository contractRepository;
    private final OfferClient offerClient;
    private final PropertyOwnershipChecker propertyOwnershipChecker;
    private final CurrentUserProvider currentUserProvider;
    private final Clock clock;
    private final StatusTransitionService statusTransitionService;
    private final PaymentScheduleService paymentScheduleService;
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
            Clock clock,
            StatusTransitionService statusTransitionService,
            PaymentScheduleService paymentScheduleService) {
        this.contractRepository = contractRepository;
        this.offerClient = offerClient;
        this.propertyOwnershipChecker = propertyOwnershipChecker;
        this.currentUserProvider = currentUserProvider;
        this.clock = clock;
        this.statusTransitionService = statusTransitionService;
        this.paymentScheduleService = paymentScheduleService;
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

    /**
     * Activates a DRAFT contract and generates its monthly payment schedule inside one transaction
     * (FR-32, SCRUM-164).
     *
     * <p>Locks the contract row with {@code PESSIMISTIC_WRITE} so concurrent activation requests
     * serialize cleanly: the second request sees {@code ACTIVE} and returns {@code 409 Conflict}.
     * Contracts whose {@code startDate} is already in the past are still allowed to activate; their
     * installments start as {@code PENDING} until the overdue job (SCRUM-169) transitions them.
     */
    public ContractResponse activate(Long contractId) {
        Long currentUserId = currentUserProvider.require().id();

        Contract contract = contractRepository.findByIdForUpdate(contractId)
                .orElseThrow(() -> new ResourceNotFoundException("Contract " + contractId + " not found"));

        PropertyOwnershipChecker.PropertyParties parties =
                propertyOwnershipChecker.findParties(contract.getPropertyId(), currentUserId).orElse(null);
        if (parties == null || !parties.isOwnerOrAgent(currentUserId)) {
            throw new ForbiddenOperationException(
                    "Only the property owner or assigned agent can activate this contract");
        }

        statusTransitionService.transition(
                "Contract",
                contract.getId(),
                contract.getStatus(),
                ContractStatus.ACTIVE,
                "user:" + currentUserId,
                CONTRACT_TRANSITIONS,
                contract::setStatus);

        Contract saved = contractRepository.save(contract);

        paymentScheduleService.createSchedule(new ScheduleCommand(
                saved.getId(),
                saved.getStartDate(),
                saved.getEndDate(),
                saved.getMonthlyRent(),
                saved.getCurrency()));

        log.info("Contract {} activated and payment schedule created by user {}", saved.getId(), currentUserId);
        return toLocalisedResponse(saved);
    }

    /** Lookup used by the maintenance module (FR-35) to verify an active lease for a tenant/property. */
    @Transactional(readOnly = true)
    public Optional<ContractResponse> findActiveContract(Long tenantId, Long propertyId) {
        return contractRepository
                .findFirstByTenantIdAndPropertyIdAndStatus(tenantId, propertyId, ContractStatus.ACTIVE)
                .map(this::toLocalisedResponse);
    }

    /**
     * Lists rental contracts scoped to the authenticated user's role, sorted newest first
     * (SCRUM-179 / SKN-46).
     */
    @Transactional(readOnly = true)
    public PageResponse<ContractResponse> list(ContractStatus status, Pageable pageable) {
        Pageable validated = normalizePageable(pageable);
        AuthenticatedUser actor = currentUserProvider.require();

        Page<Contract> contracts;
        if (actor.hasRole(AuthenticatedUser.ADMIN)) {
            contracts = contractRepository.findByOptionalStatus(status, validated);
        } else if (actor.hasRole(AuthenticatedUser.OWNER) || actor.hasRole(AuthenticatedUser.AGENT)) {
            List<Long> managedPropertyIds = propertyOwnershipChecker.findManagedPropertyIds(actor.id());
            if (managedPropertyIds == null || managedPropertyIds.isEmpty()) {
                contracts = contractRepository.findByOwnerOrTenantAndOptionalStatus(actor.id(), status, validated);
            } else {
                contracts = contractRepository.findByUserOrPropertyIdsAndOptionalStatus(
                        actor.id(), managedPropertyIds, status, validated);
            }
        } else {
            contracts = contractRepository.findByTenantIdAndOptionalStatus(actor.id(), status, validated);
        }

        return PageResponse.from(contracts.map(this::toLocalisedResponse));
    }

    public static ContractStatus parseStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return null;
        }
        try {
            return ContractStatus.valueOf(rawStatus.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Invalid contract status '" + rawStatus
                            + "'. Allowed values: DRAFT, ACTIVE, COMPLETED, TERMINATED");
        }
    }

    private static Pageable normalizePageable(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            return PageRequest.of(0, DEFAULT_PAGE_SIZE, NEWEST_FIRST);
        }
        int pageNumber = pageable.getPageNumber();
        int pageSize = pageable.getPageSize();
        if (pageNumber < 0) {
            throw new IllegalArgumentException("page must be greater than or equal to 0");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return PageRequest.of(pageNumber, pageSize, NEWEST_FIRST);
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
