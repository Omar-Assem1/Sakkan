package com.sakan.admin.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.tags.IntegrationTest;
import com.sakan.support.tags.RegressionTest;
import com.sakan.user.domain.AuthProvider;
import com.sakan.user.domain.Role;
import com.sakan.user.domain.RoleName;
import com.sakan.user.domain.User;
import com.sakan.user.repository.RoleRepository;
import com.sakan.user.repository.UserRepository;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@RegressionTest
@AutoConfigureMockMvc
@Transactional
class AdminStaffCreationIT extends AbstractIntegrationTest {

    private static final String USERS = "/api/admin/users";
    private static final String STAFF_JSON = """
            {"username":"staff_new","email":"staff_new@sakan.test","password":"StaffPass123","phone":"+201012345678"}
            """;

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;

    private User createUser(String username, RoleName roleName) {
        Role role = roles.findByName(roleName).orElseThrow();
        return users.saveAndFlush(User.builder()
                .username(username)
                .email(username + "@sakan.test")
                .passwordHash(passwordEncoder.encode("FixturePass123"))
                .authProvider(AuthProvider.LOCAL)
                .enabled(true)
                .roles(new HashSet<>(Set.of(role)))
                .build());
    }

    private static RequestPostProcessor asRole(User actor, String role) {
        return user(String.valueOf(actor.getId())).roles(role);
    }

    @Test
    void adminCreatesOnlyEnabledStaffAccountWithEncodedPasswordAndAuditActor() throws Exception {
        User admin = createUser("staff_create_admin", RoleName.ADMIN);

        mvc.perform(post(USERS).with(asRole(admin, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAFF_JSON))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.username").value("staff_new"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.roles[0]").value("MAINTENANCE_STAFF"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password_hash").doesNotExist());

        User created = users.findByUsername("staff_new").orElseThrow();
        assertThat(created.getPasswordHash()).isNotEqualTo("StaffPass123");
        assertThat(passwordEncoder.matches("StaffPass123", created.getPasswordHash())).isTrue();
        assertThat(created.getRoles()).extracting(Role::getName).containsExactly(RoleName.MAINTENANCE_STAFF);

        Long grantedBy = jdbc.queryForObject(
                "select ur.granted_by from user_roles ur join roles r on r.id = ur.role_id "
                        + "where ur.user_id = ? and r.name = 'MAINTENANCE_STAFF'",
                Long.class, created.getId());
        assertThat(grantedBy).isEqualTo(admin.getId());
    }

    @Test
    void nonAdminCannotCreateMaintenanceStaff() throws Exception {
        User owner = createUser("staff_create_owner", RoleName.OWNER);

        mvc.perform(post(USERS).with(asRole(owner, "OWNER"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAFF_JSON))
                .andExpect(status().isForbidden());

        assertThat(users.existsByUsername("staff_new")).isFalse();
    }

    @Test
    void anonymousCallerCannotCreateMaintenanceStaff() throws Exception {
        mvc.perform(post(USERS).contentType(MediaType.APPLICATION_JSON).content(STAFF_JSON))
                .andExpect(status().isUnauthorized());
        assertThat(users.existsByUsername("staff_new")).isFalse();
    }

    @Test
    void duplicateUsernameReturnsConflictWithoutCreatingAnotherAccount() throws Exception {
        User admin = createUser("staff_duplicate_admin", RoleName.ADMIN);
        createUser("staff_new", RoleName.OWNER);

        mvc.perform(post(USERS).with(asRole(admin, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAFF_JSON))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(users.findAll().stream().filter(user -> user.getUsername().equals("staff_new"))).hasSize(1);
    }

    @Test
    void duplicateEmailIsCaseInsensitiveAndReturnsConflict() throws Exception {
        User admin = createUser("staff_email_admin", RoleName.ADMIN);
        users.saveAndFlush(User.builder().username("staff_existing_email").email("STAFF_NEW@sakan.test")
                .passwordHash(passwordEncoder.encode("FixturePass123"))
                .authProvider(AuthProvider.LOCAL).enabled(true)
                .roles(new HashSet<>(Set.of(roles.findByName(RoleName.OWNER).orElseThrow()))).build());

        mvc.perform(post(USERS).with(asRole(admin, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAFF_JSON))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(users.existsByUsername("staff_new")).isFalse();
    }

    @Test
    void invalidStaffRequestReturnsValidationProblem() throws Exception {
        User admin = createUser("staff_invalid_admin", RoleName.ADMIN);

        mvc.perform(post(USERS).with(asRole(admin, "ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"x\",\"email\":\"bad\",\"password\":\"short\",\"phone\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(users.existsByUsername("x")).isFalse();
    }

    @Test
    void publicRegistrationCannotSelfAssignMaintenanceStaff() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"self_staff","email":"self_staff@sakan.test","password":"StaffPass123","phone":"+201012345678","role":"MAINTENANCE_STAFF"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(users.existsByUsername("self_staff")).isFalse();
    }

    @Test
    void adminCannotChooseTheRoleInTheCreateRequest() throws Exception {
        User admin = createUser("staff_role_admin", RoleName.ADMIN);

        mvc.perform(post(USERS).with(asRole(admin, "ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"staff_role_injected","email":"staff_role_injected@sakan.test","password":"StaffPass123","phone":"+201012345678","role":"ADMIN"}
                                """))
                .andExpect(status().isBadRequest());

        assertThat(users.existsByUsername("staff_role_injected")).isFalse();
    }
}
