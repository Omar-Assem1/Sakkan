package com.sakan.lead.web;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.GlobalExceptionHandler;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.service.LeadService;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class LeadSecurityTest {

    private static final AuthenticatedUser OWNER =
            new AuthenticatedUser(10L, Set.of(AuthenticatedUser.OWNER));
    private static final AuthenticatedUser BUYER =
            new AuthenticatedUser(12L, Set.of(AuthenticatedUser.BUYER_TENANT));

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
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listInbox_mapsForbiddenOperationTo403() throws Exception {
        when(currentUser.require()).thenReturn(BUYER);
        when(leadService.listInbox(BUYER, null, 0, 20))
                .thenThrow(new ForbiddenOperationException("Only owners and agents can view the leads inbox"));

        mvc.perform(get("/api/leads")).andExpect(status().isForbidden());
    }

    @Test
    void updateStatus_mapsForbiddenOwnershipFailureTo403() throws Exception {
        when(currentUser.require()).thenReturn(OWNER);
        when(leadService.updateStatus(5L, LeadStatus.CONTACTED, OWNER))
                .thenThrow(new ForbiddenOperationException("You do not own or manage this listing's leads"));

        mvc.perform(patch("/api/leads/5/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONTACTED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateStatus_mapsInvalidTransitionTo409() throws Exception {
        when(currentUser.require()).thenReturn(OWNER);
        when(leadService.updateStatus(5L, LeadStatus.NEW, OWNER))
                .thenThrow(new InvalidStatusTransitionException("Invalid status transition from CLOSED to NEW"));

        mvc.perform(patch("/api/leads/5/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"NEW\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void updateStatus_mapsMissingLeadTo404() throws Exception {
        when(currentUser.require()).thenReturn(OWNER);
        when(leadService.updateStatus(999L, LeadStatus.CONTACTED, OWNER))
                .thenThrow(new ResourceNotFoundException("Lead 999 not found"));

        mvc.perform(patch("/api/leads/999/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONTACTED\"}"))
                .andExpect(status().isNotFound());
    }
}
