package com.sakan.maintenance.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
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
import com.sakan.common.event.StatusChangedEvent;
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
import com.sakan.support.tags.RegressionTest;
import com.sakan.user.domain.AuthProvider;
import com.sakan.user.domain.Role;
import com.sakan.user.domain.RoleName;
import com.sakan.user.domain.User;
import com.sakan.user.repository.RoleRepository;
import com.sakan.user.repository.UserRepository;

@Transactional
class MaintenanceTicketHistoryAndVisibilityIT extends AbstractIntegrationTest {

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
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mvc;
    private User tenant1;
    private User tenant2;
    private User ownerA;
    private User ownerB;
    private User agentA;
    private User agentB;
    private User staff1;
    private User staff2;
    private User admin;
    private Property propertyA;
    private Property propertyB;
    private Contract contractA1;
    private Contract contractA2;
    private Contract contractB2;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        tenant1 = saveUser("hist_tenant_1", RoleName.BUYER_TENANT);
        tenant2 = saveUser("hist_tenant_2", RoleName.BUYER_TENANT);
        ownerA = saveUser("hist_owner_a", RoleName.OWNER);
        ownerB = saveUser("hist_owner_b", RoleName.OWNER);
        agentA = saveUser("hist_agent_a", RoleName.AGENT);
        agentB = saveUser("hist_agent_b", RoleName.AGENT);
        staff1 = saveUser("hist_staff_1", RoleName.MAINTENANCE_STAFF);
        staff2 = saveUser("hist_staff_2", RoleName.MAINTENANCE_STAFF);
        admin = saveUser("hist_admin", RoleName.ADMIN);

        propertyA = saveRentedProperty(ownerA.getId(), agentA.getId(), "Zamalek Apt A");
        propertyB = saveRentedProperty(ownerB.getId(), agentB.getId(), "Maadi Villa B");

        contractA1 = saveActiveContract(9301L, propertyA.getId(), ownerA.getId(), tenant1.getId());
        contractA2 = saveActiveContract(9302L, propertyA.getId(), ownerA.getId(), tenant2.getId());
        contractB2 = saveActiveContract(9303L, propertyB.getId(), ownerB.getId(), tenant2.getId());
    }

    @Test
    @RegressionTest
    @DisplayName("Full HTTP lifecycle records 5 ordered history entries in occurredAt DESC, id DESC order")
    void fullLifecycle_recordsFiveOrderedHistoryEntries() throws Exception {
        String createBody = """
                {
                  "propertyId": %d,
                  "category": "PLUMBING",
                  "priority": "HIGH",
                  "title": "Kitchen drain leak",
                  "description": "Pipe beneath kitchen drain drips steadily."
                }
                """.formatted(propertyA.getId());

        MvcResult created = mvc.perform(post(TICKETS_BASE)
                        .with(csrf())
                        .with(user(String.valueOf(tenant1.getId())).roles("BUYER_TENANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn();
        long ticketId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();

        mvc.perform(patch(TICKETS_BASE + "/" + ticketId + "/assign")
                        .with(csrf())
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\": " + staff1.getId() + "}"))
                .andExpect(status().isOk());

        mvc.perform(patch(TICKETS_BASE + "/" + ticketId + "/assign")
                        .with(csrf())
                        .with(user(String.valueOf(agentA.getId())).roles("AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\": " + staff2.getId() + "}"))
                .andExpect(status().isOk());

        mvc.perform(patch(TICKETS_BASE + "/" + ticketId + "/start")
                        .with(csrf())
                        .with(user(String.valueOf(staff2.getId())).roles("MAINTENANCE_STAFF")))
                .andExpect(status().isOk());

        mvc.perform(patch(TICKETS_BASE + "/" + ticketId + "/resolve")
                        .with(csrf())
                        .with(user(String.valueOf(staff2.getId())).roles("MAINTENANCE_STAFF")))
                .andExpect(status().isOk());

        mvc.perform(get(TICKETS_BASE + "/" + ticketId + "/history")
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].previousStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[0].newStatus").value("RESOLVED"))
                .andExpect(jsonPath("$[0].assignedStaffId").value(staff2.getId()))
                .andExpect(jsonPath("$[0].changedBy").value("user:" + staff2.getId()))
                .andExpect(jsonPath("$[1].previousStatus").value("ASSIGNED"))
                .andExpect(jsonPath("$[1].newStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[1].assignedStaffId").value(staff2.getId()))
                .andExpect(jsonPath("$[1].changedBy").value("user:" + staff2.getId()))
                .andExpect(jsonPath("$[2].previousStatus").value("ASSIGNED"))
                .andExpect(jsonPath("$[2].newStatus").value("ASSIGNED"))
                .andExpect(jsonPath("$[2].assignedStaffId").value(staff2.getId()))
                .andExpect(jsonPath("$[2].changedBy").value("user:" + agentA.getId()))
                .andExpect(jsonPath("$[3].previousStatus").value("OPEN"))
                .andExpect(jsonPath("$[3].newStatus").value("ASSIGNED"))
                .andExpect(jsonPath("$[3].assignedStaffId").value(staff1.getId()))
                .andExpect(jsonPath("$[3].changedBy").value("user:" + ownerA.getId()))
                .andExpect(jsonPath("$[4].previousStatus").value(nullValue()))
                .andExpect(jsonPath("$[4].newStatus").value("OPEN"))
                .andExpect(jsonPath("$[4].assignedStaffId").value(nullValue()))
                .andExpect(jsonPath("$[4].changedBy").value("user:" + tenant1.getId()));
    }

    @Test
    @RegressionTest
    @DisplayName("Foreign module StatusChangedEvent writes zero rows to maintenance_ticket_history")
    void foreignStatusChangedEvent_writesNoMaintenanceHistoryRows() {
        eventPublisher.publishEvent(new StatusChangedEvent(
                "CONTRACT", "12345", "DRAFT", "ACTIVE", "user:" + ownerA.getId(), Instant.now()));

        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM maintenance_ticket_history", Integer.class);
        assertThat(count).isZero();
    }

    @Test
    @RegressionTest
    @DisplayName("Anonymous callers receive 401 on GET /tickets, GET /{id}, and GET /{id}/history")
    void anonymous_allGetEndpoints_return401() throws Exception {
        MaintenanceTicket ticket = saveTicket(
                propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.PLUMBING, TicketPriority.HIGH, TicketStatus.OPEN, null, Instant.now());

        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.GET, TICKETS_BASE);
        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.GET, TICKETS_BASE + "/" + ticket.getId());
        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.GET, TICKETS_BASE + "/" + ticket.getId() + "/history");
    }

    @Test
    @RegressionTest
    @DisplayName("Role-scoped visibility across GET /tickets, GET /{id}, and GET /{id}/history plus unknown ID 404")
    void roleScopedVisibility_listDetailAndHistory_enforcesStrictBoundaries() throws Exception {
        Instant now = Instant.now();
        MaintenanceTicket t1 = saveTicket(
                propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.PLUMBING, TicketPriority.HIGH, TicketStatus.ASSIGNED, staff1.getId(), now.minusSeconds(30));
        MaintenanceTicket t2 = saveTicket(
                propertyA.getId(), contractA2.getId(), tenant2.getId(),
                TicketCategory.ELECTRICAL, TicketPriority.LOW, TicketStatus.OPEN, null, now.minusSeconds(20));
        MaintenanceTicket t3 = saveTicket(
                propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.HVAC, TicketPriority.URGENT, TicketStatus.IN_PROGRESS, staff2.getId(), now.minusSeconds(10));
        MaintenanceTicket t4 = saveTicket(
                propertyB.getId(), contractB2.getId(), tenant2.getId(),
                TicketCategory.GENERAL, TicketPriority.MEDIUM, TicketStatus.ASSIGNED, staff2.getId(), now);

        // BUYER_TENANT 1 sees only own tickets (t1, t3), never Tenant 2's t2 even on the same property
        mvc.perform(get(TICKETS_BASE)
                        .with(user(String.valueOf(tenant1.getId())).roles("BUYER_TENANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].id", containsInAnyOrder(t1.getId().intValue(), t3.getId().intValue())));
        mvc.perform(get(TICKETS_BASE + "/" + t1.getId())
                        .with(user(String.valueOf(tenant1.getId())).roles("BUYER_TENANT")))
                .andExpect(status().isOk());
        mvc.perform(get(TICKETS_BASE + "/" + t1.getId() + "/history")
                        .with(user(String.valueOf(tenant1.getId())).roles("BUYER_TENANT")))
                .andExpect(status().isOk());
        mvc.perform(get(TICKETS_BASE + "/" + t2.getId())
                        .with(user(String.valueOf(tenant1.getId())).roles("BUYER_TENANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get(TICKETS_BASE + "/" + t2.getId() + "/history")
                        .with(user(String.valueOf(tenant1.getId())).roles("BUYER_TENANT")))
                .andExpect(status().isForbidden());

        // OWNER A and AGENT A see only Property A tickets (t1, t2, t3), never Property B's t4
        for (User manager : new User[]{ownerA, agentA}) {
            String role = manager.getId().equals(ownerA.getId()) ? "OWNER" : "AGENT";
            mvc.perform(get(TICKETS_BASE)
                            .with(user(String.valueOf(manager.getId())).roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(3)))
                    .andExpect(jsonPath("$.content[*].id", containsInAnyOrder(
                            t1.getId().intValue(), t2.getId().intValue(), t3.getId().intValue())));
            mvc.perform(get(TICKETS_BASE + "/" + t4.getId())
                            .with(user(String.valueOf(manager.getId())).roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(get(TICKETS_BASE + "/" + t4.getId() + "/history")
                            .with(user(String.valueOf(manager.getId())).roles(role)))
                    .andExpect(status().isForbidden());
        }

        // MAINTENANCE_STAFF 1 sees only t1 (never unassigned t2 or staff2's t3/t4)
        mvc.perform(get(TICKETS_BASE)
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(t1.getId()));
        mvc.perform(get(TICKETS_BASE + "/" + t1.getId())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF")))
                .andExpect(status().isOk());
        mvc.perform(get(TICKETS_BASE + "/" + t2.getId())
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF")))
                .andExpect(status().isForbidden());
        mvc.perform(get(TICKETS_BASE + "/" + t3.getId() + "/history")
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF")))
                .andExpect(status().isForbidden());

        // ADMIN sees all 4 tickets and histories
        mvc.perform(get(TICKETS_BASE)
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(4)));
        mvc.perform(get(TICKETS_BASE + "/" + t4.getId())
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get(TICKETS_BASE + "/" + t4.getId() + "/history")
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN")))
                .andExpect(status().isOk());

        // Unknown ticket ID -> 404 ProblemDetail
        mvc.perform(get(TICKETS_BASE + "/" + UNKNOWN_ID)
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
        mvc.perform(get(TICKETS_BASE + "/" + UNKNOWN_ID + "/history")
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @RegressionTest
    @DisplayName("propertyId filter returns 403 for out-of-scope roles and 200 for ADMIN and in-scope roles")
    void propertyIdFilterGuard_blocksOutOfScopeAndAllowsInScope() throws Exception {
        Instant now = Instant.now();
        saveTicket(propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.PLUMBING, TicketPriority.HIGH, TicketStatus.ASSIGNED, staff1.getId(), now);
        MaintenanceTicket propBTicket = saveTicket(propertyB.getId(), contractB2.getId(), tenant2.getId(),
                TicketCategory.GENERAL, TicketPriority.LOW, TicketStatus.ASSIGNED, staff2.getId(), now);

        String propBParam = String.valueOf(propertyB.getId());

        mvc.perform(get(TICKETS_BASE).param("propertyId", propBParam)
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get(TICKETS_BASE).param("propertyId", propBParam)
                        .with(user(String.valueOf(agentA.getId())).roles("AGENT")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get(TICKETS_BASE).param("propertyId", propBParam)
                        .with(user(String.valueOf(tenant1.getId())).roles("BUYER_TENANT")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get(TICKETS_BASE).param("propertyId", propBParam)
                        .with(user(String.valueOf(staff1.getId())).roles("MAINTENANCE_STAFF")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mvc.perform(get(TICKETS_BASE).param("propertyId", propBParam)
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(propBTicket.getId()));
        mvc.perform(get(TICKETS_BASE).param("propertyId", propBParam)
                        .with(user(String.valueOf(ownerB.getId())).roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
        mvc.perform(get(TICKETS_BASE).param("propertyId", propBParam)
                        .with(user(String.valueOf(tenant2.getId())).roles("BUYER_TENANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
        mvc.perform(get(TICKETS_BASE).param("propertyId", propBParam)
                        .with(user(String.valueOf(staff2.getId())).roles("MAINTENANCE_STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    @DisplayName("GET /tickets supports combined filters, pagination, and non-alphabetical PRIORITY severity sorting")
    void listTickets_filtersPaginationAndSeveritySorting() throws Exception {
        Instant base = Instant.parse("2026-12-01T10:00:00Z");
        saveTicket(propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.GENERAL, TicketPriority.LOW, TicketStatus.RESOLVED, staff1.getId(), base);
        saveTicket(propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.HVAC, TicketPriority.MEDIUM, TicketStatus.IN_PROGRESS, staff1.getId(), base.plusSeconds(10));
        saveTicket(propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.ELECTRICAL, TicketPriority.HIGH, TicketStatus.ASSIGNED, staff1.getId(), base.plusSeconds(20));
        MaintenanceTicket urgentPlumbing = saveTicket(propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.PLUMBING, TicketPriority.URGENT, TicketStatus.OPEN, null, base.plusSeconds(30));

        // Combined filters
        mvc.perform(get(TICKETS_BASE)
                        .param("status", "OPEN")
                        .param("priority", "URGENT")
                        .param("category", "PLUMBING")
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(urgentPlumbing.getId()));

        // Pagination (page 0 vs page 1 of size 2 across 4 tickets)
        mvc.perform(get(TICKETS_BASE)
                        .param("page", "0")
                        .param("size", "2")
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2));

        mvc.perform(get(TICKETS_BASE)
                        .param("page", "1")
                        .param("size", "2")
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.page").value(1));

        // Severity sorting (must be URGENT->HIGH->MEDIUM->LOW, not alphabetical URGENT->MEDIUM->LOW->HIGH)
        mvc.perform(get(TICKETS_BASE)
                        .param("sortBy", "PRIORITY")
                        .param("sortDir", "DESC")
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].priority", contains("URGENT", "HIGH", "MEDIUM", "LOW")));

        mvc.perform(get(TICKETS_BASE)
                        .param("sortBy", "PRIORITY")
                        .param("sortDir", "ASC")
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].priority", contains("LOW", "MEDIUM", "HIGH", "URGENT")));
    }

    @ParameterizedTest(name = "invalid query param {0}={1} returns 400 ProblemDetail")
    @CsvSource({"status,INVALID", "sortBy,INVALID", "propertyId,0", "propertyId,-5"})
    @DisplayName("GET /tickets rejects invalid enum or non-positive propertyId query parameters with 400 ProblemDetail")
    void listTickets_invalidEnumQueryParam_returns400ProblemDetail(String param, String value) throws Exception {
        mvc.perform(get(TICKETS_BASE)
                        .param(param, value)
                        .with(user(String.valueOf(admin.getId())).roles("ADMIN"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @RegressionTest
    @DisplayName("Multi-role OWNER + BUYER_TENANT sees managed property tickets and own tenant tickets without leaking co-tenant tickets")
    void multiRoleOwnerAndTenant_unionsAuthorizedScopesWithoutCrossTenantLeak() throws Exception {
        Instant now = Instant.now();
        Contract ownerATenantLeaseOnB = saveActiveContract(9304L, propertyB.getId(), ownerB.getId(), ownerA.getId());
        Property propertyC = saveRentedProperty(ownerB.getId(), agentB.getId(), "Heliopolis Flat C");

        MaintenanceTicket managedOnA = saveTicket(
                propertyA.getId(), contractA1.getId(), tenant1.getId(),
                TicketCategory.PLUMBING, TicketPriority.HIGH, TicketStatus.OPEN, null, now.minusSeconds(20));
        MaintenanceTicket ownTenantTicketOnB = saveTicket(
                propertyB.getId(), ownerATenantLeaseOnB.getId(), ownerA.getId(),
                TicketCategory.HVAC, TicketPriority.MEDIUM, TicketStatus.OPEN, null, now.minusSeconds(10));
        // Another tenant's ticket on Property B (which ownerA rents as a tenant, NOT manages as an owner)
        saveTicket(
                propertyB.getId(), contractB2.getId(), tenant2.getId(),
                TicketCategory.ELECTRICAL, TicketPriority.URGENT, TicketStatus.OPEN, null, now);

        // Unfiltered GET /tickets returns managed Property A ticket + own tenant ticket on Property B (excluding tenant2's ticket on B)
        mvc.perform(get(TICKETS_BASE)
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER", "BUYER_TENANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].id", containsInAnyOrder(
                        managedOnA.getId().intValue(), ownTenantTicketOnB.getId().intValue())));

        // Filtering ?propertyId=propertyB returns ONLY ownerA's own tenant ticket on Property B
        mvc.perform(get(TICKETS_BASE)
                        .param("propertyId", String.valueOf(propertyB.getId()))
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER", "BUYER_TENANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(ownTenantTicketOnB.getId()));

        // Unrelated Property C returns 403
        mvc.perform(get(TICKETS_BASE)
                        .param("propertyId", String.valueOf(propertyC.getId()))
                        .with(user(String.valueOf(ownerA.getId())).roles("OWNER", "BUYER_TENANT")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    private User saveUser(String username, RoleName roleName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        return userRepository.saveAndFlush(User.builder()
                .username(username)
                .email(username + "@sakan.test")
                .phone("+201012345678")
                .authProvider(AuthProvider.LOCAL)
                .enabled(true)
                .roles(new HashSet<>(Set.of(role)))
                .build());
    }

    private Property saveRentedProperty(Long ownerId, Long agentId, String title) {
        Property property = new Property();
        property.setOwnerId(ownerId);
        property.setAgentId(agentId);
        property.setTitle(title);
        property.setDescription("Seeded property for history/visibility IT");
        property.setPurpose(PropertyPurpose.RENT);
        property.setPropertyTypeId(1L);
        property.setLocationId(1L);
        property.setPrice(new BigDecimal("20000.00"));
        property.setCurrency(Currency.EGP);
        property.setBedrooms(2);
        property.setBathrooms(2);
        property.setAreaSqm(new BigDecimal("140.00"));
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
        contract.setMonthlyRent(new BigDecimal("20000.00"));
        contract.setCurrency(Currency.EGP);
        contract.setStatus(ContractStatus.ACTIVE);
        return contractRepository.saveAndFlush(contract);
    }

    private MaintenanceTicket saveTicket(
            Long propertyId,
            Long contractId,
            Long tenantId,
            TicketCategory category,
            TicketPriority priority,
            TicketStatus status,
            Long assignedStaffId,
            Instant createdAt) {
        MaintenanceTicket ticket = MaintenanceTicket.open(
                propertyId,
                contractId,
                tenantId,
                category,
                priority,
                category.name() + " issue",
                "Description for " + priority.name() + " issue",
                null,
                createdAt);
        ticket.setStatus(status);
        ticket.setAssignedStaffId(assignedStaffId);
        return ticketRepository.saveAndFlush(ticket);
    }
}
