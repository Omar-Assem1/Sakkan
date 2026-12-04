package com.sakan.contract;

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
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.contract.service.ContractService;
import com.sakan.contract.service.OfferClient;
import com.sakan.contract.service.PropertyOwnershipChecker;
import com.sakan.payment.service.PaymentScheduleService;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@ExtendWith(MockitoExtension.class)
class ContractListServiceTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private ContractRepository contractRepository;

    @Mock
    private OfferClient offerClient;

    @Mock
    private PropertyOwnershipChecker propertyOwnershipChecker;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private PaymentScheduleService paymentScheduleService;

    private ContractService contractService;

    @BeforeEach
    void setUp() {
        contractService = new ContractService(
                contractRepository,
                offerClient,
                propertyOwnershipChecker,
                currentUserProvider,
                FIXED_CLOCK,
                new StatusTransitionService(event -> {}),
                paymentScheduleService);
    }

    @Test
    @DisplayName("BUYER_TENANT sees only contracts where tenantId matches them, sorted newest first")
    void list_tenantSeesOwnTenantContractsNewestFirst() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT)));

        Contract contract = sampleContract(1L, 50L, 10L, 20L, ContractStatus.ACTIVE);
        Pageable requestPage = PageRequest.of(0, 20);
        when(contractRepository.findByTenantIdAndOptionalStatus(eq(20L), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(contract), requestPage, 1));

        PageResponse<ContractResponse> response = contractService.list(null, requestPage);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().id()).isEqualTo(1L);
        assertThat(response.content().getFirst().tenantId()).isEqualTo(20L);
        verifyNoInteractions(propertyOwnershipChecker);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(contractRepository).findByTenantIdAndOptionalStatus(eq(20L), isNull(), pageableCaptor.capture());
        Sort.Order createdAtOrder = pageableCaptor.getValue().getSort().getOrderFor("createdAt");
        assertThat(createdAtOrder).isNotNull();
        assertThat(createdAtOrder.isDescending()).isTrue();
    }

    @Test
    @DisplayName("OWNER/AGENT sees contracts for properties they own or manage via managed-property lookup")
    void list_ownerOrAgentSeesManagedPropertyContracts() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(11L, Set.of(AuthenticatedUser.AGENT)));
        when(propertyOwnershipChecker.findManagedPropertyIds(11L)).thenReturn(List.of(50L, 51L));

        Contract contract = sampleContract(2L, 50L, 10L, 20L, ContractStatus.DRAFT);
        Pageable requestPage = PageRequest.of(0, 10);
        when(contractRepository.findByUserOrPropertyIdsAndOptionalStatus(
                eq(11L), eq(List.of(50L, 51L)), eq(ContractStatus.DRAFT), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(contract), requestPage, 1));

        PageResponse<ContractResponse> response = contractService.list(ContractStatus.DRAFT, requestPage);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().status()).isEqualTo(ContractStatus.DRAFT);
        verify(propertyOwnershipChecker).findManagedPropertyIds(11L);
    }

    @Test
    @DisplayName("ADMIN sees all contracts with optional status filter")
    void list_adminSeesAllContractsWithOptionalStatus() {
        when(currentUserProvider.require())
                .thenReturn(new AuthenticatedUser(1L, Set.of(AuthenticatedUser.ADMIN)));

        Contract c1 = sampleContract(3L, 50L, 10L, 20L, ContractStatus.ACTIVE);
        Pageable requestPage = PageRequest.of(0, 20);
        when(contractRepository.findByOptionalStatus(eq(ContractStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(c1), requestPage, 1));

        PageResponse<ContractResponse> response = contractService.list(ContractStatus.ACTIVE, requestPage);

        assertThat(response.content()).hasSize(1);
        assertThat(response.totalElements()).isEqualTo(1);
        verifyNoInteractions(propertyOwnershipChecker);
        verify(contractRepository).findByOptionalStatus(eq(ContractStatus.ACTIVE), any(Pageable.class));
    }

    @Test
    @DisplayName("Page size over 100 throws IllegalArgumentException (400 Bad Request)")
    void list_pageSizeOver100_throwsBadRequest() {
        assertThatThrownBy(() -> contractService.list(null, PageRequest.of(0, 101)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("100");
        verifyNoInteractions(contractRepository);
    }

    @Test
    @DisplayName("ContractService.parseStatus rejects unknown status string with IllegalArgumentException (400)")
    void parseStatus_invalidValue_throwsBadRequest() {
        assertThat(ContractService.parseStatus(null)).isNull();
        assertThat(ContractService.parseStatus("  ")).isNull();
        assertThat(ContractService.parseStatus("active")).isEqualTo(ContractStatus.ACTIVE);
        assertThatThrownBy(() -> ContractService.parseStatus("NOT_A_STATUS"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Contract sampleContract(
            Long id, Long propertyId, Long ownerId, Long tenantId, ContractStatus status) {
        Contract c = new Contract();
        c.setId(id);
        c.setOfferId(100L + id);
        c.setPropertyId(propertyId);
        c.setOwnerId(ownerId);
        c.setTenantId(tenantId);
        c.setStartDate(LocalDate.of(2026, 12, 1));
        c.setEndDate(LocalDate.of(2027, 12, 1));
        c.setMonthlyRent(new BigDecimal("15000.00"));
        c.setCurrency(Currency.EGP);
        c.setStatus(status);
        c.setCreatedAt(Instant.parse("2026-12-01T10:00:00Z"));
        c.setUpdatedAt(Instant.parse("2026-12-01T10:00:00Z"));
        return c;
    }
}
