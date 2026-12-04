package com.sakan.contract.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.sakan.common.domain.Currency;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.contract.service.ContractService;
import com.sakan.contract.service.OfferClient;
import com.sakan.contract.service.OfferSnapshot;
import com.sakan.contract.service.PropertyOwnershipChecker;
import com.sakan.contract.service.PropertyOwnershipChecker.PropertyParties;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.security.EndpointSecurityAssertions;
import com.sakan.support.security.Role;
import com.sakan.support.tags.IntegrationTest;
import com.sakan.support.tags.RegressionTest;

@RegressionTest
@IntegrationTest
@Transactional
class ContractControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CurrentUserProvider currentUserProvider;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("POST /api/contracts rejects unauthenticated with 401 and non-OWNER/AGENT roles with 403")
    void security_enforcesOwnerOrAgentRoleOnCreateContract() throws Exception {
        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.POST, "/api/contracts");

        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusMonths(12);
        String validBody = """
                {"offerId": 100, "startDate": "%s", "endDate": "%s"}
                """.formatted(start, end);

        for (Role forbiddenRole : new Role[]{Role.BUYER_TENANT, Role.MAINTENANCE_STAFF, Role.ADMIN}) {
            mvc.perform(post("/api/contracts")
                            .with(csrf())
                            .with(user("99").roles(forbiddenRole.name()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(validBody))
                    .andExpect(status().isForbidden());
        }

        // OWNER and AGENT pass @PreAuthorize and hit @Valid DTO validation (400 on empty body)
        mvc.perform(post("/api/contracts")
                        .with(csrf())
                        .with(user("10").roles("OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/contracts")
                        .with(csrf())
                        .with(user("11").roles("AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("V50 contract table persists DRAFT contract and supports repository queries")
    void repository_persistsContractAndQueriesByOfferAndActiveLease() {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusMonths(12);

        Contract contract = newContract(5001L, 100L, 10L, 20L, start, end, new BigDecimal("15000.00"));
        Contract saved = contractRepository.saveAndFlush(contract);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getStatus()).isEqualTo(ContractStatus.DRAFT);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(contractRepository.existsByOfferId(5001L)).isTrue();
        assertThat(contractRepository.findByOfferId(5001L)).isPresent();
        assertThat(contractRepository.findFirstByTenantIdAndPropertyIdAndStatus(20L, 100L, ContractStatus.ACTIVE))
                .isEmpty();

        saved.setStatus(ContractStatus.ACTIVE);
        contractRepository.saveAndFlush(saved);
        assertThat(contractRepository.findFirstByTenantIdAndPropertyIdAndStatus(20L, 100L, ContractStatus.ACTIVE))
                .isPresent();
    }

    @Test
    @DisplayName("V50 UNIQUE(offer_id) constraint rejects duplicate contracts for the same offer")
    void dbConstraint_uniqueOfferId_rejectsDuplicateContract() {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusMonths(6);

        contractRepository.saveAndFlush(newContract(6001L, 100L, 10L, 20L, start, end, new BigDecimal("12000.00")));

        Contract duplicate = newContract(6001L, 100L, 10L, 20L, start, end, new BigDecimal("12000.00"));
        assertThatThrownBy(() -> contractRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("V50 CHECK constraint rejects end_date <= start_date")
    void dbConstraint_checkDateRange_rejectsEndNotAfterStart() {
        LocalDate start = LocalDate.now().plusDays(2);

        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO contract (offer_id, property_id, owner_id, tenant_id, start_date, end_date, monthly_rent, currency, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                7001L, 100L, 10L, 20L, start, start, new BigDecimal("10000.00"), "EGP", "DRAFT"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("V50 CHECK constraint rejects monthly_rent <= 0")
    void dbConstraint_checkPositiveRent_rejectsNonPositiveRent() {
        LocalDate start = LocalDate.now().plusDays(2);

        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO contract (offer_id, property_id, owner_id, tenant_id, start_date, end_date, monthly_rent, currency, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                7002L, 100L, 10L, 20L, start, start.plusMonths(6), BigDecimal.ZERO, "EGP", "DRAFT"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("ContractService createFromOffer persists DRAFT contract to real PostGIS with real property ownerId")
    void serviceCreateFlow_persistsContractRowInRealPostgresDatabase() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = start.plusMonths(12);
        long offerId = 8001L;
        long propertyId = 50L;
        long ownerId = 10L;
        long agentId = 11L;
        long tenantId = 20L;

        OfferClient stubOfferClient = id -> new OfferSnapshot(
                offerId, propertyId, tenantId, new BigDecimal("15000.00"), "EGP", "ACCEPTED");
        PropertyOwnershipChecker stubOwnershipChecker = (propId, userId) ->
                Optional.of(new PropertyParties(ownerId, agentId));

        ContractService service = new ContractService(
                contractRepository,
                stubOfferClient,
                stubOwnershipChecker,
                currentUserProvider,
                fixedClock,
                new StatusTransitionService(event -> {}),
                command -> List.of());

        ContractResponse created = service.createFromOffer(new CreateContractRequest(offerId, start, end), agentId);

        assertThat(created.id()).isNotNull();
        Contract persisted = contractRepository.findById(created.id()).orElseThrow();
        assertThat(persisted.getOfferId()).isEqualTo(offerId);
        assertThat(persisted.getPropertyId()).isEqualTo(propertyId);
        assertThat(persisted.getOwnerId()).isEqualTo(ownerId);
        assertThat(persisted.getTenantId()).isEqualTo(tenantId);
        assertThat(persisted.getMonthlyRent()).isEqualByComparingTo(new BigDecimal("15000.00"));
        assertThat(persisted.getCurrency()).isEqualTo(Currency.EGP);
        assertThat(persisted.getStatus()).isEqualTo(ContractStatus.DRAFT);
    }

    private static Contract newContract(
            Long offerId, Long propertyId, Long ownerId, Long tenantId,
            LocalDate startDate, LocalDate endDate, BigDecimal monthlyRent) {
        Contract c = new Contract();
        c.setOfferId(offerId);
        c.setPropertyId(propertyId);
        c.setOwnerId(ownerId);
        c.setTenantId(tenantId);
        c.setStartDate(startDate);
        c.setEndDate(endDate);
        c.setMonthlyRent(monthlyRent);
        c.setCurrency(Currency.EGP);
        c.setStatus(ContractStatus.DRAFT);
        return c;
    }
}
