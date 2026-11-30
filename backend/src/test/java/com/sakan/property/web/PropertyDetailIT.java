package com.sakan.property.web;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.sakan.property.domain.PropertyImage;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyImageRepository;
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
class PropertyDetailIT extends AbstractIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PropertyRepository propertyRepository;
    @Autowired private PropertyImageRepository imageRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JwtProperties jwtProperties;

    private User owner;
    private Property published;
    private Property draft;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        owner = userRepository.save(User.builder()
                .username("detailowner" + suffix)
                .email("detailowner" + suffix + "@example.test")
                .phone("+201001234567")
                .authProvider(AuthProvider.LOCAL)
                .seededAdmin(false)
                .enabled(true)
                .roles(new HashSet<>(Set.of(roleRepository.findByName(RoleName.OWNER).orElseThrow())))
                .build());

        Long typeId = jdbc.queryForObject(
                "INSERT INTO property_type (name_en, name_ar) VALUES (?, ?) RETURNING id",
                Long.class, "DetailType" + suffix, "نوع" + suffix);
        Long locationId = jdbc.queryForObject(
                "INSERT INTO location (location_type, name_en, name_ar) VALUES ('GOVERNORATE', ?, ?) RETURNING id",
                Long.class, "DetailGov" + suffix, "محافظة" + suffix);

        published = saveProperty(owner.getId(), "Published Villa " + suffix, typeId, locationId, PropertyStatus.PUBLISHED);
        draft = saveProperty(owner.getId(), "Draft Flat " + suffix, typeId, locationId, PropertyStatus.DRAFT);

        PropertyImage img = new PropertyImage();
        img.setPropertyId(published.getId());
        img.setStoragePath(published.getId() + "/main.jpg");
        img.setThumbnailPath(published.getId() + "/thumb.jpg");
        img.setMimeType("image/jpeg");
        img.setFileSize(1024L);
        img.setDisplayOrder(0);
        img.setPrimary(true);
        imageRepository.saveAndFlush(img);
    }

    @Test
    void getDetail_returnsImagesStatusAndContactPhoneForPublishedListing() throws Exception {
        mvc.perform(get("/api/properties/" + published.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.contactPhone").value("+201001234567"))
                .andExpect(jsonPath("$.images[0].url").value("/api/property-images/" + published.getId() + "/main.jpg"));
    }

    @Test
    void getDetail_returns404ForDraftViewedByAnonymousAnd200ForOwner() throws Exception {
        mvc.perform(get("/api/properties/" + draft.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/api/properties/99999999")).andExpect(status().isNotFound());

        mvc.perform(get("/api/properties/" + draft.getId())
                        .header("Authorization", "Bearer " + tokenFor(owner, "OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    private Property saveProperty(Long ownerId, String title, Long typeId, Long locationId, PropertyStatus status) {
        Property p = new Property();
        p.setOwnerId(ownerId);
        p.setTitle(title);
        p.setPurpose(PropertyPurpose.RENT);
        p.setPropertyTypeId(typeId);
        p.setLocationId(locationId);
        p.setPrice(new BigDecimal("10000.00"));
        p.setCurrency(Currency.EGP);
        p.setBedrooms(2);
        p.setBathrooms(1);
        p.setAreaSqm(new BigDecimal("100.00"));
        p.setStatus(status);
        return propertyRepository.saveAndFlush(p);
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
