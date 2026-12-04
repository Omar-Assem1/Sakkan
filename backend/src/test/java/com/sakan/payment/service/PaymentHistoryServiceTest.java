package com.sakan.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.sakan.common.domain.Currency;
import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;
import com.sakan.payment.dto.PaymentHistoryFilter;
import com.sakan.payment.dto.PaymentResponse;
import com.sakan.payment.repository.PaymentRepository;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@ExtendWith(MockitoExtension.class)
class PaymentHistoryServiceTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ContractPartyLookup contractPartyLookup;

    @Mock
    private CurrentUserProvider currentUserProvider;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(
                paymentRepository,
                contractPartyLookup,
                currentUserProvider,
                new StatusTransitionService(event -> {}),
                FIXED_CLOCK);
    }

    @Test
    @DisplayName("Tenant sees only payments belonging to their own contracts")
    void history_tenantSeesOwnContractPaymentsOnly() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));
        when(contractPartyLookup.findContractIdsForUser(20L)).thenReturn(List.of(42L));

        Payment p1 = payment(1L, 42L, LocalDate.of(2026, 12, 1), PaymentStatus.PENDING);
        Pageable pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "dueDate"));
        when(paymentRepository.findScopedHistory(eq(List.of(42L)), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p1), pageable, 1));

        PageResponse<PaymentResponse> result = paymentService.history(PaymentHistoryFilter.empty(), pageable);

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().getFirst().contractId()).isEqualTo(42L);
        assertThat(result.totalElements()).isEqualTo(1);
        verify(contractPartyLookup).findContractIdsForUser(20L);
    }

    @Test
    @DisplayName("Owner sees only payments belonging to contracts they own or manage")
    void history_ownerSeesOwnContractPaymentsOnly() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(10L, Set.of(AuthenticatedUser.OWNER)));
        when(contractPartyLookup.findContractIdsForUser(10L)).thenReturn(List.of(42L, 43L));

        Payment p1 = payment(1L, 42L, LocalDate.of(2026, 12, 1), PaymentStatus.PAID);
        Payment p2 = payment(2L, 43L, LocalDate.of(2027, 1, 1), PaymentStatus.PENDING);
        Pageable pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "dueDate"));
        when(paymentRepository.findScopedHistory(eq(List.of(42L, 43L)), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p1, p2), pageable, 2));

        PageResponse<PaymentResponse> result = paymentService.history(PaymentHistoryFilter.empty(), pageable);

        assertThat(result.content()).hasSize(2);
        assertThat(result.content()).extracting(PaymentResponse::contractId).containsExactly(42L, 43L);
    }

    @Test
    @DisplayName("ADMIN sees all payments without contract ownership scoping")
    void history_adminSeesAllPayments() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(1L, Set.of(AuthenticatedUser.ADMIN)));

        Payment p1 = payment(1L, 42L, LocalDate.of(2026, 12, 1), PaymentStatus.PENDING);
        Payment p2 = payment(2L, 99L, LocalDate.of(2027, 1, 1), PaymentStatus.OVERDUE);
        Pageable pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "dueDate"));
        when(paymentRepository.findAdminHistory(isNull(), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p1, p2), pageable, 2));

        PageResponse<PaymentResponse> result = paymentService.history(PaymentHistoryFilter.empty(), pageable);

        assertThat(result.content()).hasSize(2);
        verifyNoInteractions(contractPartyLookup);
        verify(paymentRepository).findAdminHistory(isNull(), isNull(), isNull(), isNull(), any(Pageable.class));
    }

    @Test
    @DisplayName("Filtering by another user's contractId returns an empty page without leaking existence")
    void history_otherUsersContractId_returnsEmptyPage() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));
        when(contractPartyLookup.findContractIdsForUser(20L)).thenReturn(List.of(42L));

        PaymentHistoryFilter filter = new PaymentHistoryFilter(null, 999L, null, null);
        Pageable pageable = PageRequest.of(0, 20);

        PageResponse<PaymentResponse> result = paymentService.history(filter, pageable);

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
        verifyNoInteractions(paymentRepository);
    }

    @Test
    @DisplayName("Status filter and from/to dueDate range filter are forwarded to repository")
    void history_statusAndDateRangeFilters_forwardedToRepository() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));
        when(contractPartyLookup.findContractIdsForUser(20L)).thenReturn(List.of(42L));

        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2027, 3, 31);
        PaymentHistoryFilter filter = new PaymentHistoryFilter(PaymentStatus.OVERDUE, 42L, from, to);
        Pageable pageable = PageRequest.of(1, 5);

        Payment overdue = payment(3L, 42L, LocalDate.of(2027, 1, 1), PaymentStatus.OVERDUE);
        when(paymentRepository.findScopedHistory(eq(List.of(42L)), eq(PaymentStatus.OVERDUE), eq(from), eq(to), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(overdue), pageable, 6));

        PageResponse<PaymentResponse> result = paymentService.history(filter, pageable);

        assertThat(result.content()).hasSize(1);
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(5);
        assertThat(result.totalElements()).isEqualTo(6);
        assertThat(result.totalPages()).isEqualTo(2);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(paymentRepository).findScopedHistory(
                eq(List.of(42L)), eq(PaymentStatus.OVERDUE), eq(from), eq(to), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(5);
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("dueDate")).isNotNull();
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("dueDate").isAscending()).isTrue();
    }

    @Test
    @DisplayName("Page size greater than 100 throws IllegalArgumentException (400 Bad Request)")
    void history_pageSizeOver100_throwsBadRequest() {
        Pageable tooLarge = PageRequest.of(0, 101);

        assertThatThrownBy(() -> paymentService.history(PaymentHistoryFilter.empty(), tooLarge))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("100");
        verifyNoInteractions(paymentRepository);
    }

    @Test
    @DisplayName("Invalid status or invalid ISO date in PaymentHistoryFilter.fromRaw throws IllegalArgumentException (400)")
    void filterParse_invalidStatusOrDate_throwsBadRequest() {
        assertThatThrownBy(() -> PaymentHistoryFilter.fromRaw("UNKNOWN_STATUS", null, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> PaymentHistoryFilter.fromRaw(null, null, "15-12-2026", null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> PaymentHistoryFilter.fromRaw(null, null, null, "not-a-date"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> PaymentHistoryFilter.fromRaw(null, null, "2027-02-01", "2027-01-01"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Payment payment(Long id, Long contractId, LocalDate dueDate, PaymentStatus status) {
        Payment p = new Payment();
        p.setId(id);
        p.setContractId(contractId);
        p.setPeriodStart(dueDate);
        p.setPeriodEnd(dueDate.plusMonths(1).minusDays(1));
        p.setDueDate(dueDate);
        p.setAmount(new BigDecimal("15000.00"));
        p.setCurrency(Currency.EGP);
        p.setStatus(status);
        p.setPaidAt(status == PaymentStatus.PAID ? Instant.parse("2026-12-02T10:00:00Z") : null);
        return p;
    }
}
