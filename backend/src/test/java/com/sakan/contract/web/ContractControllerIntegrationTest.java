package com.sakan.contract.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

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
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.repository.ContractRepository;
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
