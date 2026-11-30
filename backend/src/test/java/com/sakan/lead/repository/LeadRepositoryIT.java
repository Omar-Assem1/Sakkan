package com.sakan.lead.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.domain.Currency;
import com.sakan.lead.domain.Lead;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.tags.RegressionTest;
import com.sakan.user.domain.AuthProvider;
import com.sakan.user.domain.User;
import com.sakan.user.repository.UserRepository;

@Transactional
@RegressionTest
class LeadRepositoryIT extends AbstractIntegrationTest {

    @Autowired private LeadRepository leadRepository;
    @Autowired private PropertyRepository propertyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private Long ownerAId;
    private Long ownerBId;
    private Long agentAId;
    private Long seekerId;
    private Long propOwnerAId;
    private Long propOwnerBWithAgentAId;
    private Long propOwnerBOnlyId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        ownerAId = saveUser("ownera" + suffix).getId();
        ownerBId = saveUser("ownerb" + suffix).getId();
        agentAId = saveUser("agenta" + suffix).getId();
        seekerId = saveUser("seeker" + suffix).getId();

        Long typeId = jdbc.queryForObject(
                "INSERT INTO property_type (name_en, name_ar) VALUES (?, ?) RETURNING id",
                Long.class, "Lead type " + suffix, "نوع " + suffix);
        Long locationId = jdbc.queryForObject(
                "INSERT INTO location (location_type, name_en, name_ar) VALUES ('GOVERNORATE', ?, ?) RETURNING id",
                Long.class, "Lead gov " + suffix, "محافظة " + suffix);

        propOwnerAId = saveProperty(ownerAId, null, "Owner A Villa", typeId, locationId).getId();
        propOwnerBWithAgentAId = saveProperty(ownerBId, agentAId, "Owner B Managed Flat", typeId, locationId).getId();
        propOwnerBOnlyId = saveProperty(ownerBId, null, "Owner B Private Flat", typeId, locationId).getId();
    }

    @Test
    void findInboxForOwnerOrAgent_filtersStrictlyByOwnershipOrAssignedAgent() {
        Lead leadA = saveLead(propOwnerAId, seekerId, LeadStatus.NEW);
        Lead leadBManaged = saveLead(propOwnerBWithAgentAId, seekerId, LeadStatus.CONTACTED);
        Lead leadBPrivate = saveLead(propOwnerBOnlyId, seekerId, LeadStatus.NEW);

        PageRequest page = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));

        var ownerAInbox = leadRepository.findInboxForOwnerOrAgent(ownerAId, null, page);
        assertEquals(1, ownerAInbox.getTotalElements());
        assertEquals(leadA.getId(), ownerAInbox.getContent().get(0).id());
        assertEquals("Owner A Villa", ownerAInbox.getContent().get(0).propertyTitle());

        var agentAInbox = leadRepository.findInboxForOwnerOrAgent(agentAId, null, page);
        assertEquals(1, agentAInbox.getTotalElements());
        assertEquals(leadBManaged.getId(), agentAInbox.getContent().get(0).id());

        var ownerBInbox = leadRepository.findInboxForOwnerOrAgent(ownerBId, null, page);
        assertEquals(2, ownerBInbox.getTotalElements());
        assertTrue(ownerBInbox.getContent().stream().anyMatch(l -> l.id().equals(leadBManaged.getId())));
        assertTrue(ownerBInbox.getContent().stream().anyMatch(l -> l.id().equals(leadBPrivate.getId())));

        var ownerBNewOnly = leadRepository.findInboxForOwnerOrAgent(ownerBId, LeadStatus.NEW, page);
        assertEquals(1, ownerBNewOnly.getTotalElements());
        assertEquals(leadBPrivate.getId(), ownerBNewOnly.getContent().get(0).id());
    }

    private User saveUser(String username) {
        return userRepository.saveAndFlush(User.builder()
                .username(username)
                .email(username + "@example.test")
                .authProvider(AuthProvider.LOCAL)
                .seededAdmin(false)
                .enabled(true)
                .roles(new HashSet<>())
                .build());
    }

    private Property saveProperty(Long ownerId, Long agentId, String title, Long typeId, Long locationId) {
        Property p = new Property();
        p.setOwnerId(ownerId);
        p.setAgentId(agentId);
        p.setTitle(title);
        p.setPurpose(PropertyPurpose.RENT);
        p.setPropertyTypeId(typeId);
        p.setLocationId(locationId);
        p.setPrice(new BigDecimal("10000.00"));
        p.setCurrency(Currency.EGP);
        p.setBedrooms(2);
        p.setBathrooms(1);
        p.setAreaSqm(new BigDecimal("110.00"));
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
}
