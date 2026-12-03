package com.sakan.maintenance.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;
import com.sakan.common.domain.Currency;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.TestUserFixtures;
import com.sakan.support.security.EndpointSecurityAssertions;
import com.sakan.support.security.Role;
import com.sakan.support.tags.RegressionTest;

@Transactional
class MaintenanceTicketControllerIT extends AbstractIntegrationTest {

    private static final String TICKETS_URL = "/api/maintenance/tickets";
    private static final long OWNER_ID = 701L;
    private static final long AGENT_ID = 702L;
    private static final long ACTIVE_TENANT_ID = 711L;
    private static final long DRAFT_TENANT_ID = 712L;
    private static final long COMPLETED_TENANT_ID = 713L;
    private static final long TERMINATED_TENANT_ID = 714L;
    private static final long NO_CONTRACT_TENANT_ID = 715L;
    private static final long NON_EXISTENT_PROPERTY_ID = 999_999_999L;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mvc;
    private Property leasedProperty;
    private Contract activeContract;

    @BeforeEach
    void setUp() {
        TestUserFixtures.ensureUsers(
                jdbcTemplate,
                OWNER_ID,
                AGENT_ID,
                ACTIVE_TENANT_ID,
                DRAFT_TENANT_ID,
                COMPLETED_TENANT_ID,
                TERMINATED_TENANT_ID,
                NO_CONTRACT_TENANT_ID);

        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        leasedProperty = saveRentedProperty(OWNER_ID, AGENT_ID);

        // Seed contract states directly without relying on SKN-44 activation endpoints
        activeContract = saveContract(9101L, leasedProperty.getId(), OWNER_ID, ACTIVE_TENANT_ID, ContractStatus.ACTIVE);
        saveContract(9102L, leasedProperty.getId(), OWNER_ID, DRAFT_TENANT_ID, ContractStatus.DRAFT);
        saveContract(9103L, leasedProperty.getId(), OWNER_ID, COMPLETED_TENANT_ID, ContractStatus.COMPLETED);
        saveContract(9104L, leasedProperty.getId(), OWNER_ID, TERMINATED_TENANT_ID, ContractStatus.TERMINATED);
    }

    @Test
    @RegressionTest
    @DisplayName("POST /api/maintenance/tickets by BUYER_TENANT with ACTIVE contract returns 201, Location header, and persists row")
    void submitTicket_activeContract_returns201WithLocationAndPersistsRow() throws Exception {
        String body = """
                {
                  "propertyId": %d,
                  "category": "PLUMBING",
                  "priority": "HIGH",
                  "title": "Leaking bathroom pipe",
                  "description": "Pipe under the bathroom sink leaks whenever the faucet runs.",
                  "preferredVisitTime": "Weekdays 17:00-19:00"
                }
                """.formatted(leasedProperty.getId());

        MvcResult result = mvc.perform(post(TICKETS_URL)
                        .with(csrf())
                        .with(user(String.valueOf(ACTIVE_TENANT_ID)).roles("BUYER_TENANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.propertyId").value(leasedProperty.getId()))
                .andExpect(jsonPath("$.contractId").value(activeContract.getId()))
                .andExpect(jsonPath("$.tenantId").value(ACTIVE_TENANT_ID))
                .andExpect(jsonPath("$.assignedStaffId").value(nullValue()))
                .andExpect(jsonPath("$.category").value("PLUMBING"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.title").value("Leaking bathroom pipe"))
                .andExpect(jsonPath("$.description").value("Pipe under the bathroom sink leaks whenever the faucet runs."))
                .andExpect(jsonPath("$.preferredVisitTime").value("Weekdays 17:00-19:00"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();

        long createdId = ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
        assertThat(result.getResponse().getHeader("Location")).endsWith(TICKETS_URL + "/" + createdId);

        Integer rowCount = jdbcTemplate.queryForObject(
                """
                SELECT count(*) FROM maintenance_ticket
                WHERE id = ? AND property_id = ? AND contract_id = ? AND tenant_id = ?
                  AND assigned_staff_id IS NULL AND status = 'OPEN'
                """,
                Integer.class,
                createdId,
                leasedProperty.getId(),
                activeContract.getId(),
                ACTIVE_TENANT_ID);
        assertThat(rowCount).isEqualTo(1);
    }

    static Stream<Arguments> nonActiveContractTenants() {
        return Stream.of(
                Arguments.of("no contract", NO_CONTRACT_TENANT_ID),
                Arguments.of("DRAFT contract", DRAFT_TENANT_ID),
                Arguments.of("COMPLETED contract", COMPLETED_TENANT_ID),
                Arguments.of("TERMINATED contract", TERMINATED_TENANT_ID));
    }

    @ParameterizedTest(name = "BUYER_TENANT with {0} gets 403 ProblemDetail")
    @MethodSource("nonActiveContractTenants")
    @RegressionTest
    @DisplayName("POST /api/maintenance/tickets rejects BUYER_TENANT without an ACTIVE contract with 403 ProblemDetail")
    void submitTicket_withoutActiveContract_returns403ProblemDetail(String caseName, long tenantId) throws Exception {
        mvc.perform(post(TICKETS_URL)
                        .with(csrf())
                        .with(user(String.valueOf(tenantId)).roles("BUYER_TENANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(validPayload(leasedProperty.getId())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    @DisplayName("POST /api/maintenance/tickets for non-existent propertyId returns 403 ProblemDetail without 404 enumeration leak")
    void submitTicket_nonExistentProperty_returns403ProblemDetail() throws Exception {
        // Must return 403 (same as no active lease) rather than 404 to avoid property ID enumeration
        mvc.perform(post(TICKETS_URL)
                        .with(csrf())
                        .with(user(String.valueOf(ACTIVE_TENANT_ID)).roles("BUYER_TENANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(validPayload(NON_EXISTENT_PROPERTY_ID)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @ParameterizedTest(name = "role {0} is rejected with 403 for both valid and malformed JSON")
    @EnumSource(value = Role.class, names = {"OWNER", "AGENT", "ADMIN", "MAINTENANCE_STAFF"})
    @RegressionTest
    @DisplayName("POST /api/maintenance/tickets rejects non-tenant roles with 403 ProblemDetail before JSON parsing and @Valid")
    void submitTicket_nonTenantRoles_returns403ProblemDetailBeforeValidation(Role forbiddenRole) throws Exception {
        mvc.perform(post(TICKETS_URL)
                        .with(csrf())
                        .with(user("888").roles(forbiddenRole.name()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(validPayload(leasedProperty.getId())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        // Malformed JSON verifies URL-level SecurityConfig role rule fires before Jackson / @Valid (403, not 400)
        mvc.perform(post(TICKETS_URL)
                        .with(csrf())
                        .with(user("888").roles(forbiddenRole.name()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("{malformed"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @RegressionTest
    @DisplayName("POST /api/maintenance/tickets without JWT returns 401 Unauthorized ProblemDetail")
    void submitTicket_anonymous_returns401Unauthorized() throws Exception {
        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.POST, TICKETS_URL);

        mvc.perform(post(TICKETS_URL)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(validPayload(leasedProperty.getId())))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    static Stream<Arguments> invalidPayloads() {
        String tooLongVisitTime = "x".repeat(201);
        return Stream.of(
                Arguments.of("null propertyId", """
                        {"propertyId": null, "category": "PLUMBING", "priority": "HIGH", "title": "Leak", "description": "Pipe leak"}
                        """),
                Arguments.of("invalid category", """
                        {"propertyId": 1, "category": "NOT_A_CATEGORY", "priority": "HIGH", "title": "Leak", "description": "Pipe leak"}
                        """),
                Arguments.of("invalid priority", """
                        {"propertyId": 1, "category": "PLUMBING", "priority": "CRITICAL", "title": "Leak", "description": "Pipe leak"}
                        """),
                Arguments.of("blank title", """
                        {"propertyId": 1, "category": "PLUMBING", "priority": "HIGH", "title": "   ", "description": "Pipe leak"}
                        """),
                Arguments.of("blank description", """
                        {"propertyId": 1, "category": "PLUMBING", "priority": "HIGH", "title": "Leak", "description": "   "}
                        """),
                Arguments.of("preferredVisitTime > 200 chars", """
                        {"propertyId": 1, "category": "PLUMBING", "priority": "HIGH", "title": "Leak", "description": "Pipe leak", "preferredVisitTime": "%s"}
                        """.formatted(tooLongVisitTime)));
    }

    @ParameterizedTest(name = "invalid payload ({0}) returns 400 ProblemDetail")
    @MethodSource("invalidPayloads")
    @DisplayName("POST /api/maintenance/tickets rejects invalid DTOs and malformed enums with 400 ProblemDetail")
    void submitTicket_invalidPayload_returns400ProblemDetail(String caseName, String payload) throws Exception {
        mvc.perform(post(TICKETS_URL)
                        .with(csrf())
                        .with(user(String.valueOf(ACTIVE_TENANT_ID)).roles("BUYER_TENANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").isNotEmpty());
    }

    private static String validPayload(long propertyId) {
        return """
                {
                  "propertyId": %d,
                  "category": "PLUMBING",
                  "priority": "MEDIUM",
                  "title": "Water heater issue",
                  "description": "No hot water in the master bathroom."
                }
                """.formatted(propertyId);
    }

    private Property saveRentedProperty(Long ownerId, Long agentId) {
        Property property = new Property();
        property.setOwnerId(ownerId);
        property.setAgentId(agentId);
        property.setTitle("Zamalek Rental Apartment");
        property.setDescription("Property seeded for maintenance ticket integration tests");
        property.setPurpose(PropertyPurpose.RENT);
        property.setPropertyTypeId(1L);
        property.setLocationId(1L);
        property.setPrice(new BigDecimal("18000.00"));
        property.setCurrency(Currency.EGP);
        property.setBedrooms(2);
        property.setBathrooms(2);
        property.setAreaSqm(new BigDecimal("130.00"));
        property.setStatus(PropertyStatus.RENTED);
        return propertyRepository.saveAndFlush(property);
    }

    private Contract saveContract(
            Long offerId, Long propertyId, Long ownerId, Long tenantId, ContractStatus status) {
        LocalDate start = LocalDate.now().minusMonths(1);
        Contract contract = new Contract();
        contract.setOfferId(offerId);
        contract.setPropertyId(propertyId);
        contract.setOwnerId(ownerId);
        contract.setTenantId(tenantId);
        contract.setStartDate(start);
        contract.setEndDate(start.plusMonths(12));
        contract.setMonthlyRent(new BigDecimal("18000.00"));
        contract.setCurrency(Currency.EGP);
        contract.setStatus(status);
        return contractRepository.saveAndFlush(contract);
    }
}
