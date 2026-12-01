package com.sakan.maintenance.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;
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
class MaintenanceStaffControllerIT extends AbstractIntegrationTest {

    private static final String STAFF_ENDPOINT = "/api/maintenance/staff";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    private MockMvc mvc;
    private User owner;
    private User agent;
    private User admin;
    private User tenant;
    private User zStaff;
    private User aStaff;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        // Seed enabled staff out of alphabetical order to verify username ASC sorting.
        zStaff = saveUser("z_maint_staff", true, RoleName.MAINTENANCE_STAFF);
        aStaff = saveUser("a_maint_staff", true, RoleName.MAINTENANCE_STAFF);
        saveUser("disabled_maint_staff", false, RoleName.MAINTENANCE_STAFF);
        owner = saveUser("staff_it_owner", true, RoleName.OWNER);
        agent = saveUser("staff_it_agent", true, RoleName.AGENT);
        admin = saveUser("staff_it_admin", true, RoleName.ADMIN);
        tenant = saveUser("staff_it_tenant", true, RoleName.BUYER_TENANT);
    }

    @Test
    @RegressionTest
    @DisplayName("OWNER, AGENT, and ADMIN receive enabled MAINTENANCE_STAFF sorted by username ASC without PII")
    void listAvailableStaff_allowedRoles_returnsEnabledStaffSortedWithoutPii() throws Exception {
        for (Map.Entry<User, String> actor : List.of(
                Map.entry(owner, "OWNER"),
                Map.entry(agent, "AGENT"),
                Map.entry(admin, "ADMIN"))) {
            MvcResult result = mvc.perform(get(STAFF_ENDPOINT)
                            .with(user(String.valueOf(actor.getKey().getId())).roles(actor.getValue()))
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[*].id", contains(aStaff.getId().intValue(), zStaff.getId().intValue())))
                    .andExpect(jsonPath("$[*].username", contains("a_maint_staff", "z_maint_staff")))
                    .andExpect(jsonPath("$[0].email").doesNotExist())
                    .andExpect(jsonPath("$[0].phone").doesNotExist())
                    .andExpect(jsonPath("$[0].passwordHash").doesNotExist())
                    .andReturn();

            List<Map<String, Object>> items = JsonPath.read(result.getResponse().getContentAsString(), "$");
            assertThat(items).allSatisfy(item -> assertThat(item.keySet()).containsExactlyInAnyOrder("id", "username"));
        }
    }

    @Test
    @RegressionTest
    @DisplayName("BUYER_TENANT and MAINTENANCE_STAFF receive 403 ProblemDetail on GET /api/maintenance/staff")
    void listAvailableStaff_forbiddenRoles_return403ProblemDetail() throws Exception {
        mvc.perform(get(STAFF_ENDPOINT)
                        .with(user(String.valueOf(tenant.getId())).roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        mvc.perform(get(STAFF_ENDPOINT)
                        .with(user(String.valueOf(aStaff.getId())).roles("MAINTENANCE_STAFF"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @RegressionTest
    @DisplayName("Anonymous caller receives 401 on GET /api/maintenance/staff")
    void listAvailableStaff_anonymous_returns401() throws Exception {
        EndpointSecurityAssertions.assertUnauthorized(mvc, HttpMethod.GET, STAFF_ENDPOINT);
    }

    private User saveUser(String username, boolean enabled, RoleName roleName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        return userRepository.saveAndFlush(User.builder()
                .username(username)
                .email(username + "@sakan.test")
                .phone("+201012345678")
                .passwordHash("$2a$10$seededhashvaluefornotleakingpii")
                .authProvider(AuthProvider.LOCAL)
                .enabled(enabled)
                .roles(new HashSet<>(Set.of(role)))
                .build());
    }
}
