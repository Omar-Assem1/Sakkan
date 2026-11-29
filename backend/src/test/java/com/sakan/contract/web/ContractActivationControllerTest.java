package com.sakan.contract.web;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.GlobalExceptionHandler;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.service.ContractService;
import com.sakan.support.security.EndpointSecurityAssertions;
import com.sakan.support.security.Role;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@SpringJUnitWebConfig(ContractActivationControllerTest.TestWebSecurityConfig.class)
class ContractActivationControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ContractService contractService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(contractService);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("RBAC access matrix on POST /api/contracts/{id}/activate: 401 unauthenticated, 403 non-OWNER/AGENT, allowed for OWNER and AGENT")
    void activate_accessMatrix_enforcesOwnerAndAgentRoles() throws Exception {
        when(contractService.activate(42L)).thenReturn(activeResponse(42L));

        EndpointSecurityAssertions.assertAccessMatrix(
                mvc,
                HttpMethod.POST,
                "/api/contracts/42/activate",
                EnumSet.of(Role.OWNER, Role.AGENT));
    }

    @Test
    @DisplayName("POST /api/contracts/{id}/activate returns 200 OK with ACTIVE ContractResponse")
    void activate_validDraftContract_returns200WithActiveResponse() throws Exception {
        when(contractService.activate(42L)).thenReturn(activeResponse(42L));

        mvc.perform(post("/api/contracts/42/activate")
                        .with(csrf())
                        .with(user("10").roles("OWNER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.monthlyRent").value(15000.00))
                .andExpect(jsonPath("$.currency").value("EGP"));
    }

    @Test
    @DisplayName("POST /api/contracts/{id}/activate by non-owner/agent of the property returns 403 ProblemDetail")
    void activate_notPropertyOwnerOrAgent_returns403() throws Exception {
        when(contractService.activate(42L))
                .thenThrow(new ForbiddenOperationException("Only the property owner or assigned agent can activate this contract"));

        mvc.perform(post("/api/contracts/42/activate")
                        .with(csrf())
                        .with(user("88").roles("AGENT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    @DisplayName("POST /api/contracts/{id}/activate for unknown contract returns 404 ProblemDetail")
    void activate_unknownContract_returns404() throws Exception {
        when(contractService.activate(999L))
                .thenThrow(new ResourceNotFoundException("Contract 999 not found"));

        mvc.perform(post("/api/contracts/999/activate")
                        .with(csrf())
                        .with(user("10").roles("OWNER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Resource Not Found"));
    }

    @Test
    @DisplayName("POST /api/contracts/{id}/activate on already ACTIVE contract returns 409 ProblemDetail")
    void activate_alreadyActiveContract_returns409() throws Exception {
        when(contractService.activate(42L))
                .thenThrow(new InvalidStatusTransitionException("Invalid status transition from ACTIVE to ACTIVE"));

        mvc.perform(post("/api/contracts/42/activate")
                        .with(csrf())
                        .with(user("10").roles("OWNER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"));
    }

    private static ContractResponse activeResponse(Long id) {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        return new ContractResponse(
                id, 100L, 50L, 10L, 20L,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 12, 1),
                new BigDecimal("15000.00"),
                "EGP",
                ContractStatus.ACTIVE,
                now,
                now);
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    static class TestWebSecurityConfig {

        @Bean
        SecurityFilterChain testSecurityFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .exceptionHandling(ex -> ex
                            .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .build();
        }

        @Bean
        ContractService contractService() {
            return mock(ContractService.class);
        }

        @Bean
        ContractController contractController(ContractService contractService) {
            return new ContractController(contractService);
        }

        @Bean
        GlobalExceptionHandler globalExceptionHandler() {
            return new GlobalExceptionHandler();
        }
    }
}
