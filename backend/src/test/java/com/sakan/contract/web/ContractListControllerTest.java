package com.sakan.contract.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Pageable;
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

import com.sakan.common.exception.GlobalExceptionHandler;
import com.sakan.common.response.PageResponse;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.service.ContractService;
import com.sakan.support.security.EndpointSecurityAssertions;
import com.sakan.support.security.Role;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@SpringJUnitWebConfig(ContractListControllerTest.TestWebSecurityConfig.class)
class ContractListControllerTest {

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
    @DisplayName("RBAC access matrix on GET /api/contracts: 401 unauthenticated, allowed for BUYER_TENANT/OWNER/AGENT/ADMIN, 403 for MAINTENANCE_STAFF")
    void list_accessMatrix_enforcesAllowedRoles() throws Exception {
        PageResponse<ContractResponse> page = new PageResponse<>(List.of(sampleResponse(1L)), 0, 20, 1, 1);
        when(contractService.list(any(), any(Pageable.class))).thenReturn(page);

        EndpointSecurityAssertions.assertAccessMatrix(
                mvc,
                HttpMethod.GET,
                "/api/contracts",
                EnumSet.of(Role.BUYER_TENANT, Role.OWNER, Role.AGENT, Role.ADMIN));
    }

    @Test
    @DisplayName("GET /api/contracts returns 200 OK PageResponse with optional status filter")
    void list_validRequest_returns200PageResponse() throws Exception {
        PageResponse<ContractResponse> page = new PageResponse<>(List.of(sampleResponse(42L)), 0, 20, 1, 1);
        when(contractService.list(eq(ContractStatus.ACTIVE), any(Pageable.class))).thenReturn(page);

        mvc.perform(get("/api/contracts")
                        .param("status", "ACTIVE")
                        .param("page", "0")
                        .param("size", "20")
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(42))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("GET /api/contracts without auth returns 401 Unauthorized")
    void list_unauthenticated_returns401() throws Exception {
        mvc.perform(get("/api/contracts").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(contractService);
    }

    @Test
    @DisplayName("GET /api/contracts with invalid status or size > 100 returns 400 ProblemDetail")
    void list_invalidStatusOrSizeOver100_returns400() throws Exception {
        mvc.perform(get("/api/contracts")
                        .param("status", "BOGUS")
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mvc.perform(get("/api/contracts")
                        .param("size", "101")
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(contractService);
    }

    private static ContractResponse sampleResponse(Long id) {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        return new ContractResponse(
                id,
                100L,
                50L,
                10L,
                20L,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 12, 1),
                new BigDecimal("15000.00"),
                "EGP",
                ContractStatus.ACTIVE,
                now,
                now,
                "Maadi",
                List.of("Pool"));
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
