package com.sakan.lead.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.domain.Currency;
import com.sakan.lead.domain.LeadChannel;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.repository.LeadRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.TestUserFixtures;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.RegressionTest;

@Transactional
@AutoConfigureMockMvc
@RegressionTest
class LeadControllerIT extends AbstractIntegrationTest {
    private static final long OWNER_ID = 881L;
    private static final long AGENT_ID = 882L;
    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PropertyRepository properties;
    @Autowired private LeadRepository leads;
    private Property published;

    @BeforeEach
    void setUp() {
        TestUserFixtures.ensureUsers(jdbc, OWNER_ID, AGENT_ID, 883L);
        jdbc.update("UPDATE users SET phone = ? WHERE id = ?", "+201001112222", OWNER_ID);
        jdbc.update("UPDATE users SET phone = ? WHERE id = ?", "+201009998888", AGENT_ID);
        published = property(PropertyStatus.PUBLISHED);
    }

    @Test
    @RegressionTest
    void anonymousVisitorRecordsLeadAndGetsAssignedAgentsWhatsAppLink() throws Exception {
        mvc.perform(post("/api/leads").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":" + published.getId() + "}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.leadId").isNumber())
                .andExpect(jsonPath("$.whatsappUrl").value(org.hamcrest.Matchers.containsString("wa.me/201009998888")))
                .andExpect(jsonPath("$.whatsappUrl").value(org.hamcrest.Matchers.containsString("text=")));

        var saved = leads.findAll().getFirst();
        assertThat(saved.getPropertyId()).isEqualTo(published.getId());
        assertThat(saved.getInterestedUserId()).isNull();
        assertThat(saved.getChannel()).isEqualTo(LeadChannel.WHATSAPP);
        assertThat(saved.getStatus()).isEqualTo(LeadStatus.NEW);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }

    @Test
    void fallsBackToOwnerWhenAssignedAgentHasNoValidPhone() throws Exception {
        jdbc.update("UPDATE users SET phone = NULL WHERE id = ?", AGENT_ID);
        mvc.perform(post("/api/leads").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":" + published.getId() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.whatsappUrl").value(org.hamcrest.Matchers.containsString("wa.me/201001112222")));
    }

    @Test
    void recordsAuthenticatedInterestedUser() throws Exception {
        mvc.perform(post("/api/leads").with(user("883").roles("BUYER_TENANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":" + published.getId() + "}"))
                .andExpect(status().isCreated());
        assertThat(leads.findAll().getFirst().getInterestedUserId()).isEqualTo(883L);
    }

    @Test
    void missingAgentAndOwnerPhonesReturnConflictWithoutSavingLead() throws Exception {
        jdbc.update("UPDATE users SET phone = NULL WHERE id IN (?, ?)", AGENT_ID, OWNER_ID);
        mvc.perform(post("/api/leads").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":" + published.getId() + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.type").value("https://api.sakan.com/errors/lead-contact-unavailable"));
        assertThat(leads.count()).isZero();
    }

    @Test
    void draftListingIsNotContactableAndCreatesNoLead() throws Exception {
        Property draft = property(PropertyStatus.DRAFT);
        mvc.perform(post("/api/leads").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":" + draft.getId() + "}"))
                .andExpect(status().isNotFound());
        assertThat(leads.count()).isZero();
    }

    private Property property(PropertyStatus status) {
        Property p = new Property();
        p.setOwnerId(OWNER_ID); p.setAgentId(AGENT_ID); p.setTitle("شقة في القاهرة");
        p.setPurpose(PropertyPurpose.SALE); p.setPropertyTypeId(1L); p.setLocationId(1L);
        p.setPrice(new BigDecimal("1000000")); p.setCurrency(Currency.EGP);
        p.setBedrooms(2); p.setBathrooms(1); p.setAreaSqm(new BigDecimal("100")); p.setStatus(status);
        return properties.saveAndFlush(p);
    }
}
