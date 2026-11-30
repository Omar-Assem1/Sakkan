package com.sakan.common.i18n;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.tags.RegressionTest;
import com.sakan.user.domain.AuthProvider;
import com.sakan.user.domain.RoleName;
import com.sakan.user.domain.User;
import com.sakan.user.repository.RoleRepository;
import com.sakan.user.repository.UserRepository;

@RegressionTest
@AutoConfigureMockMvc
@Transactional
class LocalisedApiResponsesIT extends AbstractIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PropertyRepository propertyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JwtProperties jwtProperties;

    private Property property;
    private User buyer;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User owner = saveUser("locowner" + suffix, RoleName.OWNER);
        buyer = saveUser("locbuyer" + suffix, RoleName.BUYER_TENANT);

        Long typeId = jdbc.queryForObject(
                "INSERT INTO property_type (name_en, name_ar) VALUES (?, ?) RETURNING id",
                Long.class, "LocType" + suffix, "نوع" + suffix);
        Long locationId = jdbc.queryForObject(
                "INSERT INTO location (location_type, name_en, name_ar) VALUES ('GOVERNORATE', ?, ?) RETURNING id",
                Long.class, "New Cairo " + suffix, "القاهرة الجديدة " + suffix);
        Long amenityId = jdbc.queryForObject(
                "INSERT INTO amenity (name_en, name_ar) VALUES (?, ?) RETURNING id",
                Long.class, "Pool " + suffix, "مسبح " + suffix);

        Property p = new Property();
        p.setOwnerId(owner.getId());
        p.setTitle("Localised Villa " + suffix);
        p.setPurpose(PropertyPurpose.RENT);
        p.setPropertyTypeId(typeId);
        p.setLocationId(locationId);
        p.setPrice(new BigDecimal("12000.00"));
        p.setCurrency(Currency.EGP);
        p.setBedrooms(3);
        p.setBathrooms(2);
        p.setAreaSqm(new BigDecimal("150.00"));
        p.setAmenityIds(Set.of(amenityId));
        p.setStatus(PropertyStatus.PUBLISHED);
        property = propertyRepository.saveAndFlush(p);
    }

    @Test
    void propertyDetail_returnsEnglishOrArabicNamesPerAcceptLanguage() throws Exception {
        mvc.perform(get("/api/properties/" + property.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationName").value(org.hamcrest.Matchers.startsWith("New Cairo")))
                .andExpect(jsonPath("$.amenityNames", hasItem(org.hamcrest.Matchers.startsWith("Pool"))));

        mvc.perform(get("/api/properties/" + property.getId())
                        .header("Accept-Language", "ar;q=0.9,en;q=0.8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationName").value(org.hamcrest.Matchers.startsWith("القاهرة الجديدة")))
                .andExpect(jsonPath("$.amenityNames", hasItem(org.hamcrest.Matchers.startsWith("مسبح"))));

        mvc.perform(get("/api/properties/" + property.getId())
                        .header("Accept-Language", "fr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationName").value(org.hamcrest.Matchers.startsWith("New Cairo")));
    }

    @Test
    void offerCreation_returnsArabicLocationAndAmenityNames() throws Exception {
        String body = "{\"propertyId\":" + property.getId()
                + ",\"amount\":11000.00,\"currency\":\"EGP\",\"message\":\"Interested\"}";

        mvc.perform(post("/api/offers")
                        .header("Authorization", "Bearer " + tokenFor(buyer, "BUYER_TENANT"))
                        .header("Accept-Language", "ar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.locationName").value(org.hamcrest.Matchers.startsWith("القاهرة الجديدة")))
                .andExpect(jsonPath("$.amenityNames", hasItem(org.hamcrest.Matchers.startsWith("مسبح"))));
    }

    private User saveUser(String username, RoleName roleName) {
        var role = roleRepository.findByName(roleName).orElseThrow();
        return userRepository.save(User.builder()
                .username(username)
                .email(username + "@example.test")
                .authProvider(AuthProvider.LOCAL)
                .seededAdmin(false)
                .enabled(true)
                .roles(new HashSet<>(Set.of(role)))
                .build());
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
