package com.sakan.maintenance.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.sakan.common.domain.Currency;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.security.EndpointSecurityAssertions;
import com.sakan.support.security.Role;
import com.sakan.support.tags.RegressionTest;
import com.sakan.user.domain.AuthProvider;
import com.sakan.user.domain.RoleName;
import com.sakan.user.domain.User;
import com.sakan.user.repository.RoleRepository;
import com.sakan.user.repository.UserRepository;

@Transactional
class MaintenanceTicketLifecycleControllerIT extends AbstractIntegrationTest {

    private static final String TICKETS_BASE = "/api/maintenance/tickets";
    private static final long UNKNOWN_ID = 999_999_999L;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private MaintenanceTicketRepository ticketRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mvc;
    private User ownerA;
    private User ownerB;
    private User agentA;
    private User agentB;
    private User admin;
    private User tenant;
    private User staff1;
    private User staff2;
    private User disabledStaff;
    private Property propertyA;
    private Contract activeContract;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        ownerA = saveUser("maint_owner_a", true, RoleName.OWNER);
        ownerB = saveUser("maint_owner_b", true, RoleName.OWNER);
        agentA = saveUser("maint_agent_a", true, RoleName.AGENT);
        agentB = saveUser("maint_agent_b", true, RoleName.AGENT);
        admin = saveUser("maint_admin", true, RoleName.ADMIN);
        tenant = saveUser("maint_tenant", true, RoleName.BUYER_TENANT);
        staff1 = saveUser("maint_staff_1", true, RoleName.MAINTENANCE_STAFF);
        staff2 = saveUser("maint_staff_2", true, RoleName.MAINTENANCE_STAFF);
        disabledStaff = saveUser("maint_staff_disabled", false, RoleName.MAINTENANCE_STAFF);

        propertyA = saveRentedProperty(ownerA.getId(), agentA.getId());
        activeContract = saveActiveContract(9201L, propertyA.getId(), ownerA.getId(), tenant.getId());
    }

    @Test
    @RegressionTest
    @DisplayName("Full HTTP lifecycle: OPEN -> ASSIGNED (OWNER) -> reassigned (AGENT) -> IN_PROGRESS -> RESOLVED, plus ADMIN assignment")
    void fullLifecycle_assignReassignStartResolveAndAdminAssign_returns200AndUpdatesDb() throws Exception {
        MaintenanceTicket ticket = saveTicket(TicketStatus.OPEN, null);

        mvc.perform(patch(assignUrl(ticket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff1.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ticket.getId()))
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignedStaffId").value(staff1.getId()));
        assertTicketDbState(ticket.getId(), "ASSIGNED", staff1.getId());

        mvc.perform(patch(assignUrl(ticket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(agentA.getId())).roles("AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff2.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignedStaffId").value(staff2.getId()));
        assertTicketDbState(ticket.getId(), "ASSIGNED", staff2.getId());

        mvc.perform(patch(startUrl(ticket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff2.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assignedStaffId").value(staff2.getId()));
        assertTicketDbState(ticket.getId(), "IN_PROGRESS", staff2.getId());

        mvc.perform(patch(resolveUrl(ticket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff2.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.assignedStaffId").value(staff2.getId()));
        assertTicketDbState(ticket.getId(), "RESOLVED", staff2.getId());

        MaintenanceTicket adminTicket = saveTicket(TicketStatus.OPEN, null);
        mvc.perform(patch(assignUrl(adminTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff1.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignedStaffId").value(staff1.getId()));
        assertTicketDbState(adminTicket.getId(), "ASSIGNED", staff1.getId());
    }

    @Test
    @RegressionTest
    @DisplayName("Illegal lifecycle transitions return 409 Conflict (and unassigned OPEN /start returns 403)")
    void illegalTransitions_return409ConflictProblemDetail() throws Exception {
        MaintenanceTicket openTicket = saveTicket(TicketStatus.OPEN, null);
        // Unassigned OPEN ticket has assignedStaffId=null, so staff ownership check denies with 403 before status check
        mvc.perform(patch(startUrl(openTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        MaintenanceTicket assignedTicket = saveTicket(TicketStatus.ASSIGNED, staff1.getId());
        mvc.perform(patch(resolveUrl(assignedTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        mvc.perform(patch(assignUrl(assignedTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff1.getId())))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        MaintenanceTicket inProgressTicket = saveTicket(TicketStatus.IN_PROGRESS, staff1.getId());
        mvc.perform(patch(startUrl(inProgressTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        mvc.perform(patch(assignUrl(inProgressTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff2.getId())))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        MaintenanceTicket resolvedTicket = saveTicket(TicketStatus.RESOLVED, staff1.getId());
        mvc.perform(patch(startUrl(resolvedTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        mvc.perform(patch(resolveUrl(resolvedTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        mvc.perform(patch(assignUrl(resolvedTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff2.getId())))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @RegressionTest
    @DisplayName("Anonymous callers receive 401 Unauthorized on /assign, /start, and /resolve")
    void anonymous_allLifecycleEndpoints_return401() throws Exception {
        MaintenanceTicket ticket = saveTicket(TicketStatus.OPEN, null);

        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.PATCH, assignUrl(ticket.getId()));
        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.PATCH, startUrl(ticket.getId()));
        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.PATCH, resolveUrl(ticket.getId()));
    }

    @ParameterizedTest(name = "role {0} is rejected with 403 on /assign for valid and malformed JSON")
    @EnumSource(value = Role.class, names = {"BUYER_TENANT", "MAINTENANCE_STAFF"})
    @RegressionTest
    @DisplayName("BUYER_TENANT and MAINTENANCE_STAFF receive 403 ProblemDetail on /assign before @Valid")
    void assign_forbiddenRoles_return403BeforeValidation(Role forbiddenRole) throws Exception {
        MaintenanceTicket ticket = saveTicket(TicketStatus.OPEN, null);

        mvc.perform(patch(assignUrl(ticket.getId()))
                        .with(csrf())
                        .with(user("999").roles(forbiddenRole.name()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff1.getId())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        // Malformed JSON proves URL-level SecurityConfig blocks wrong roles with 403 before JSON parsing / @Valid
        mvc.perform(patch(assignUrl(ticket.getId()))
                        .with(csrf())
                        .with(user("999").roles(forbiddenRole.name()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("{malformed"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
    }

    @ParameterizedTest(name = "role {0} is rejected with 403 on /start and /resolve")
    @EnumSource(value = Role.class, names = {"BUYER_TENANT", "OWNER", "AGENT", "ADMIN"})
    @RegressionTest
    @DisplayName("Non-MAINTENANCE_STAFF roles receive 403 ProblemDetail on /start and /resolve")
    void startAndResolve_forbiddenRoles_return403(Role forbiddenRole) throws Exception {
        MaintenanceTicket assignedTicket = saveTicket(TicketStatus.ASSIGNED, staff1.getId());
        MaintenanceTicket inProgressTicket = saveTicket(TicketStatus.IN_PROGRESS, staff1.getId());

        mvc.perform(patch(startUrl(assignedTicket.getId()))
                        .with(csrf())
                        .with(user("999").roles(forbiddenRole.name()))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        mvc.perform(patch(resolveUrl(inProgressTicket.getId()))
                        .with(csrf())
                        .with(user("999").roles(forbiddenRole.name()))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @RegressionTest
    @DisplayName("Unrelated OWNER B, unrelated AGENT B, and non-assigned staff2 receive 403 ProblemDetail")
    void ownershipEnforcement_unrelatedOwnerAgentAndOtherStaff_return403() throws Exception {
        MaintenanceTicket openTicket = saveTicket(TicketStatus.OPEN, null);
        MaintenanceTicket assignedTicket = saveTicket(TicketStatus.ASSIGNED, staff1.getId());
        MaintenanceTicket inProgressTicket = saveTicket(TicketStatus.IN_PROGRESS, staff1.getId());

        mvc.perform(patch(assignUrl(openTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(ownerB.getId())).roles("OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff1.getId())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        mvc.perform(patch(assignUrl(openTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(agentB.getId())).roles("AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff1.getId())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        mvc.perform(patch(startUrl(assignedTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff2.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        mvc.perform(patch(resolveUrl(inProgressTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(staff2.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Unknown ticket ID and unknown staffId return 404 ProblemDetail")
    void unknownTicketOrStaff_returns404ProblemDetail() throws Exception {
        MaintenanceTicket openTicket = saveTicket(TicketStatus.OPEN, null);

        mvc.perform(patch(assignUrl(UNKNOWN_ID))
                        .with(csrf())
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(staff1.getId())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        mvc.perform(patch(startUrl(UNKNOWN_ID))
                        .with(csrf())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        mvc.perform(patch(resolveUrl(UNKNOWN_ID))
                        .with(csrf())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        mvc.perform(patch(assignUrl(openTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(assignBody(UNKNOWN_ID)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("Assigning disabled staff or non-staff users (BUYER_TENANT, OWNER) returns 400 ProblemDetail")
    void assign_disabledOrNonStaffCandidate_returns400ProblemDetail() throws Exception {
        MaintenanceTicket openTicket = saveTicket(TicketStatus.OPEN, null);

        for (long invalidStaffId : new long[]{disabledStaff.getId(), tenant.getId(), ownerA.getId()}) {
            mvc.perform(patch(assignUrl(openTicket.getId()))
                            .with(csrf())
                            .with(user(String.valueOf(ownerA.getId())).roles("OWNER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.APPLICATION_JSON)
                            .content(assignBody(invalidStaffId)))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    static Stream<Arguments> invalidAssignBodies() {
        return Stream.of(
                Arguments.of("null staffId", "{\"staffId\": null}"),
                Arguments.of("zero staffId", "{\"staffId\": 0}"),
                Arguments.of("negative staffId", "{\"staffId\": -5}"));
    }

    @ParameterizedTest(name = "{0} returns 400 ProblemDetail")
    @MethodSource("invalidAssignBodies")
    @DisplayName("PATCH /assign rejects null or non-positive staffId with 400 ProblemDetail")
    void assign_invalidStaffIdPayload_returns400ProblemDetail(String caseName, String body) throws Exception {
        MaintenanceTicket openTicket = saveTicket(TicketStatus.OPEN, null);

        mvc.perform(patch(assignUrl(openTicket.getId()))
                        .with(csrf())
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    private static String assignUrl(long ticketId) {
        return TICKETS_BASE + "/" + ticketId + "/assign";
    }

    private static String startUrl(long ticketId) {
        return TICKETS_BASE + "/" + ticketId + "/start";
    }

    private static String resolveUrl(long ticketId) {
        return TICKETS_BASE + "/" + ticketId + "/resolve";
    }

    private static String assignBody(long staffId) {
        return "{\"staffId\": " + staffId + "}";
    }

    private void assertTicketDbState(long ticketId, String expectedStatus, Long expectedStaffId) {
        Integer matches = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM maintenance_ticket WHERE id = ? AND status = ? AND assigned_staff_id = ?",
                Integer.class,
                ticketId,
                expectedStatus,
                expectedStaffId);
        assertThat(matches).isEqualTo(1);
    }

    private User saveUser(String username, boolean enabled, RoleName roleName) {
        com.sakan.user.domain.Role role = roleRepository.findByName(roleName).orElseThrow();
        return userRepository.saveAndFlush(User.builder()
                .username(username)
                .email(username + "@sakan.test")
                .phone("+201012345678")
                .authProvider(AuthProvider.LOCAL)
                .enabled(enabled)
                .roles(new HashSet<>(Set.of(role)))
                .build());
    }

    private Property saveRentedProperty(Long ownerId, Long agentId) {
        Property property = new Property();
        property.setOwnerId(ownerId);
        property.setAgentId(agentId);
        property.setTitle("Maadi Rental Villa");
        property.setDescription("Property seeded for maintenance lifecycle IT");
        property.setPurpose(PropertyPurpose.RENT);
        property.setPropertyTypeId(1L);
        property.setLocationId(1L);
        property.setPrice(new BigDecimal("22000.00"));
        property.setCurrency(Currency.EGP);
        property.setBedrooms(3);
        property.setBathrooms(2);
        property.setAreaSqm(new BigDecimal("180.00"));
        property.setStatus(PropertyStatus.RENTED);
        return propertyRepository.saveAndFlush(property);
    }

    private Contract saveActiveContract(Long offerId, Long propertyId, Long ownerId, Long tenantId) {
        LocalDate start = LocalDate.now().minusMonths(1);
        Contract contract = new Contract();
        contract.setOfferId(offerId);
        contract.setPropertyId(propertyId);
        contract.setOwnerId(ownerId);
        contract.setTenantId(tenantId);
        contract.setStartDate(start);
        contract.setEndDate(start.plusMonths(12));
        contract.setMonthlyRent(new BigDecimal("22000.00"));
        contract.setCurrency(Currency.EGP);
        contract.setStatus(ContractStatus.ACTIVE);
        return contractRepository.saveAndFlush(contract);
    }

    private MaintenanceTicket saveTicket(TicketStatus status, Long assignedStaffId) {
        MaintenanceTicket ticket = MaintenanceTicket.open(
                propertyA.getId(),
                activeContract.getId(),
                tenant.getId(),
                TicketCategory.PLUMBING,
                TicketPriority.HIGH,
                "Leaking heater valve",
                "Water leaks around the main heater valve.",
                null,
                Instant.now());
        ticket.setStatus(status);
        ticket.setAssignedStaffId(assignedStaffId);
        return ticketRepository.saveAndFlush(ticket);
    }
}
