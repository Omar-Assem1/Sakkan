package com.sakan.lead.web;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.sakan.common.config.JwtProperties;
import com.sakan.common.domain.Currency;
import com.sakan.lead.domain.Lead;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.repository.LeadRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.tags.RegressionTest;
import com.sakan.user.domain.AuthProvider;
import com.sakan.user.domain.Role;
import com.sakan.user.domain.RoleName;
import com.sakan.user.domain.User;
import com.sakan.user.repository.RoleRepository;
import com.sakan.user.repository.UserRepository;

@RegressionTest
@AutoConfigureMockMvc
@Transactional
class LeadOwnershipIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "Passw0rd1";
    private static final String PHONE = "+201012345678";

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PropertyRepository propertyRepository;
    @Autowired private LeadRepository leadRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtProperties jwtProperties;

    private User owner;
    private User otherOwner;
    private User assignedAgent;
    private User unassignedAgent;
    private User buyer;
    private User admin;
    private Lead ownerLead;
    private Lead otherOwnerLead;

    @BeforeEach
    void setUp() {
        owner = createUser("lead_owner", RoleName.OWNER);
        otherOwner = createUser("lead_other_owner", RoleName.OWNER);
        assignedAgent = createUser("lead_agent", RoleName.AGENT);
        unassignedAgent = createUser("lead_other_agent", RoleName.AGENT);
        buyer = createUser("lead_buyer", RoleName.BUYER_TENANT);
        admin = createUser("lead_admin", RoleName.ADMIN);

        Property ownerProp = saveProperty(owner.getId(), assignedAgent.getId(), "Owner Managed Villa");
        Property otherProp = saveProperty(otherOwner.getId(), null, "Other Owner Flat");

        ownerLead = saveLead(ownerProp.getId(), buyer.getId(), LeadStatus.NEW);
        otherOwnerLead = saveLead(otherProp.getId(), buyer.getId(), LeadStatus.NEW);
    }

    @Test
    void unauthenticatedRequests_return401() throws Exception {
        mvc.perform(get("/api/leads")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/leads/" + ownerLead.getId() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONTACTED\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void buyerAndAdmin_return403OnLeadsEndpoints() throws Exception {
        for (User caller : List.of(buyer, admin)) {
            String role = caller == buyer ? "BUYER_TENANT" : "ADMIN";
            mvc.perform(get("/api/leads")
                            .header("Authorization", "Bearer " + tokenFor(caller, role)))
                    .andExpect(status().isForbidden());
            mvc.perform(patch("/api/leads/" + ownerLead.getId() + "/status")
                            .header("Authorization", "Bearer " + tokenFor(caller, role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"CONTACTED\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void ownerAndAssignedAgent_seeOnlyLeadsForTheirOwnListings() throws Exception {
        mvc.perform(get("/api/leads")
                        .header("Authorization", "Bearer " + tokenFor(owner, "OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(ownerLead.getId()));

        mvc.perform(get("/api/leads")
                        .header("Authorization", "Bearer " + tokenFor(assignedAgent, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(ownerLead.getId()));

        mvc.perform(get("/api/leads")
                        .header("Authorization", "Bearer " + tokenFor(unassignedAgent, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void nonOwnerAndUnassignedAgent_cannotUpdateAnotherListingsLead() throws Exception {
        mvc.perform(patch("/api/leads/" + otherOwnerLead.getId() + "/status")
                        .header("Authorization", "Bearer " + tokenFor(owner, "OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONTACTED\"}"))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/leads/" + ownerLead.getId() + "/status")
                        .header("Authorization", "Bearer " + tokenFor(unassignedAgent, "AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONTACTED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void owner_canTransitionNewToContactedToClosed_andCannotReopenClosed() throws Exception {
        String token = tokenFor(owner, "OWNER");
        mvc.perform(patch("/api/leads/" + ownerLead.getId() + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONTACTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONTACTED"));

        mvc.perform(patch("/api/leads/" + ownerLead.getId() + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mvc.perform(patch("/api/leads/" + ownerLead.getId() + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"NEW\"}"))
                .andExpect(status().isConflict());
    }

    private User createUser(String username, RoleName... roleNames) {
        Set<Role> roles = Arrays.stream(roleNames)
                .map(n -> roleRepository.findByName(n).orElseThrow())
                .collect(Collectors.toCollection(HashSet::new));
        return userRepository.save(User.builder()
                .username(username)
                .email(username + "@sakan.com")
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .phone(PHONE)
                .authProvider(AuthProvider.LOCAL)
                .enabled(true)
                .roles(roles)
                .build());
    }

    private Property saveProperty(Long ownerId, Long agentId, String title) {
        Property p = new Property();
        p.setOwnerId(ownerId);
        p.setAgentId(agentId);
        p.setTitle(title);
        p.setPurpose(PropertyPurpose.values()[0]);
        p.setPropertyTypeId(1L);
        p.setLocationId(1L);
        p.setPrice(new BigDecimal("1000.00"));
        p.setCurrency(Currency.values()[0]);
        p.setBedrooms(2);
        p.setBathrooms(1);
        p.setAreaSqm(new BigDecimal("90.00"));
        p.setStatus(PropertyStatus.PUBLISHED);
        return propertyRepository.saveAndFlush(p);
    }

    private Lead saveLead(Long propertyId, Long userId, LeadStatus status) {
        Lead lead = new Lead();
        lead.setPropertyId(propertyId);
        lead.setUserId(userId);
        lead.setStatus(status);
        return leadRepository.saveAndFlush(lead);
    }

    private String tokenFor(User user, String role) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(jwtProperties.secret().getBytes(UTF_8)));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(user.getId()))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plus(Duration.ofHours(1)))
                .claim("username", user.getUsername())
                .claim("roles", List.of(role))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
