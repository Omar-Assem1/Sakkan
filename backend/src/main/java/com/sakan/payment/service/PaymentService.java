package com.sakan.payment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.common.statemachine.StatusTransitions;
import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;
import com.sakan.payment.dto.PaymentHistoryFilter;
import com.sakan.payment.dto.PaymentResponse;
import com.sakan.payment.repository.PaymentRepository;

/**
 * Business logic for recording simulated rental payments (FR-33, SCRUM-170) and querying payment
 * history (FR-34, SCRUM-172).
 *
 * <p>All timestamps ({@code paidAt}) are computed in UTC via the injected {@link Clock}. Never
 * imports {@code com.sakan.contract.*}; contract ownership and scoping go through
 * {@link ContractPartyLookup}.
 */
@Service
@Transactional
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
    private static final Sort DUE_DATE_ASC = Sort.by(Sort.Direction.ASC, "dueDate");
    private static final StatusTransitions<PaymentStatus> PAYMENT_TRANSITIONS =
            StatusTransitions.from(PaymentStatus.class, PaymentStatus::allowedTargets);

    private final PaymentRepository paymentRepository;
    private final ContractPartyLookup contractPartyLookup;
    private final CurrentUserProvider currentUserProvider;
    private final StatusTransitionService statusTransitionService;
    private final Clock clock;

    public PaymentService(
            PaymentRepository paymentRepository,
            ContractPartyLookup contractPartyLookup,
            CurrentUserProvider currentUserProvider,
            StatusTransitionService statusTransitionService,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.contractPartyLookup = contractPartyLookup;
        this.currentUserProvider = currentUserProvider;
        this.statusTransitionService = statusTransitionService;
        this.clock = clock;
    }

    /**
     * Records a simulated payment for a {@code PENDING} or {@code OVERDUE} installment (FR-33).
     *
     * <p>Acquires a {@code PESSIMISTIC_WRITE} row lock via {@link PaymentRepository#findByIdForUpdate}
     * so concurrent pay requests serialize cleanly: the second request sees {@code PAID} and fails
     * with {@code 409 Conflict}. Records {@code paidAt} in UTC from {@link Clock#instant()}.
     */
    public PaymentResponse pay(Long paymentId) {
        AuthenticatedUser actor = currentUserProvider.require();

        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment " + paymentId + " not found"));

        ContractParties parties = contractPartyLookup.findParties(payment.getContractId()).orElse(null);
        if (parties == null || !parties.isOwnerOrTenant(actor.id())) {
            throw new ForbiddenOperationException(
                    "Only the contract owner or tenant can record a payment for this installment");
        }

        statusTransitionService.transition(
                "Payment",
                payment.getId(),
                payment.getStatus(),
                PaymentStatus.PAID,
                "user:" + actor.id(),
                PAYMENT_TRANSITIONS,
                payment::setStatus);

        Instant paidAtUtc = clock.instant();
        payment.setPaidAt(paidAtUtc);

        Payment saved = paymentRepository.save(payment);
        log.info("Payment {} for contract {} marked PAID at {} UTC by user {}",
                saved.getId(), saved.getContractId(), paidAtUtc, actor.id());
        return PaymentResponse.from(saved);
    }

    /**
     * Returns paginated payment history sorted by {@code dueDate ASC} and scoped to the caller's
     * role (FR-34, SCRUM-172).
     *
     * <p>{@code ADMIN} sees all payments; {@code BUYER_TENANT}, {@code OWNER}, and {@code AGENT}
     * see only payments for contracts they participate in or manage. Filtering by an unrelated
     * {@code contractId} returns an empty page without leaking contract existence.
     */
    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> history(PaymentHistoryFilter filter, Pageable pageable) {
        Pageable validated = normalizePageable(pageable);
        PaymentHistoryFilter effective = filter != null ? filter : PaymentHistoryFilter.empty();
        AuthenticatedUser actor = currentUserProvider.require();

        if (actor.hasRole(AuthenticatedUser.ADMIN)) {
            Page<PaymentResponse> page = paymentRepository
                    .findAdminHistory(
                            effective.contractId(),
                            effective.status(),
                            effective.from(),
                            effective.to(),
                            validated)
                    .map(PaymentResponse::from);
            return PageResponse.from(page);
        }

        List<Long> allowedContractIds = contractPartyLookup.findContractIdsForUser(actor.id());
        if (allowedContractIds == null || allowedContractIds.isEmpty()) {
            return new PageResponse<>(List.of(), validated.getPageNumber(), validated.getPageSize(), 0L, 0);
        }

        List<Long> scopedContractIds;
        if (effective.contractId() != null) {
            if (!allowedContractIds.contains(effective.contractId())) {
                return new PageResponse<>(List.of(), validated.getPageNumber(), validated.getPageSize(), 0L, 0);
            }
            scopedContractIds = List.of(effective.contractId());
        } else {
            scopedContractIds = allowedContractIds;
        }

        Page<PaymentResponse> page = paymentRepository
                .findScopedHistory(
                        scopedContractIds,
                        effective.status(),
                        effective.from(),
                        effective.to(),
                        validated)
                .map(PaymentResponse::from);
        return PageResponse.from(page);
    }

    private static Pageable normalizePageable(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            return PageRequest.of(0, DEFAULT_PAGE_SIZE, DUE_DATE_ASC);
        }
        int pageNumber = pageable.getPageNumber();
        int pageSize = pageable.getPageSize();
        if (pageNumber < 0) {
            throw new IllegalArgumentException("page must be greater than or equal to 0");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return PageRequest.of(pageNumber, pageSize, DUE_DATE_ASC);
    }
}
