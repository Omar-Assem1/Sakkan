package com.sakan.lead.web;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.dto.LeadResponse;
import com.sakan.lead.service.LeadService;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class LeadControllerTest {

    private static final AuthenticatedUser OWNER =
            new AuthenticatedUser(10L, Set.of(AuthenticatedUser.OWNER));

    @Mock
    private LeadService leadService;

    @Mock
    private CurrentUserProvider currentUser;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new LeadController(leadService, currentUser))
                .setValidator(validator)
                .build();
    }

    @Test
    void listInbox_returns200AndPageResponse() throws Exception {
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        LeadResponse lead = new LeadResponse(
                5L,
                42L,
                "Zamalek Loft",
                99L,
                "nadia",
                "nadia@example.test",
                "+201012345678",
                LeadStatus.NEW,
                now,
                now);
        when(currentUser.require()).thenReturn(OWNER);
        when(leadService.listInbox(OWNER, null, 0, 20))
                .thenReturn(new PageResponse<>(List.of(lead), 0, 20, 1, 1));

        mvc.perform(get("/api/leads"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(5))
                .andExpect(jsonPath("$.content[0].propertyId").value(42))
                .andExpect(jsonPath("$.content[0].propertyTitle").value("Zamalek Loft"))
                .andExpect(jsonPath("$.content[0].userName").value("nadia"))
                .andExpect(jsonPath("$.content[0].status").value("NEW"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void listInbox_passesStatusAndPaginationQueryParams() throws Exception {
        when(currentUser.require()).thenReturn(OWNER);
        when(leadService.listInbox(OWNER, LeadStatus.CONTACTED, 2, 15))
                .thenReturn(new PageResponse<>(List.of(), 2, 15, 0, 0));

        mvc.perform(get("/api/leads")
                        .param("status", "CONTACTED")
                        .param("page", "2")
                        .param("size", "15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(15));

        verify(leadService).listInbox(eq(OWNER), eq(LeadStatus.CONTACTED), eq(2), eq(15));
    }

    @Test
    void listInbox_returnsEmptyPageWhenNoLeadsExist() throws Exception {
        when(currentUser.require()).thenReturn(OWNER);
        when(leadService.listInbox(OWNER, null, 0, 20))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get("/api/leads"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        verify(leadService).listInbox(eq(OWNER), isNull(), eq(0), eq(20));
    }

    @Test
    void updateStatus_returns200WithUpdatedLead() throws Exception {
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        LeadResponse updated = new LeadResponse(
                5L,
                42L,
                "Zamalek Loft",
                99L,
                "nadia",
                "nadia@example.test",
                "+201012345678",
                LeadStatus.CONTACTED,
                now,
                now);
        when(currentUser.require()).thenReturn(OWNER);
        when(leadService.updateStatus(5L, LeadStatus.CONTACTED, OWNER)).thenReturn(updated);

        mvc.perform(patch("/api/leads/5/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONTACTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.status").value("CONTACTED"));
    }

    @Test
    void updateStatus_returns400WhenStatusMissing() throws Exception {
        mvc.perform(patch("/api/leads/5/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}
