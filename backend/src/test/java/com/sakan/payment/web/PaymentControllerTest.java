package com.sakan.payment.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.sakan.common.domain.Currency;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.GlobalExceptionHandler;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.response.PageResponse;
import com.sakan.payment.domain.PaymentStatus;
import com.sakan.payment.dto.PaymentHistoryFilter;
import com.sakan.payment.dto.PaymentResponse;
import com.sakan.payment.service.PaymentService;
import com.sakan.support.security.EndpointSecurityAssertions;
import com.sakan.support.security.Role;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@SpringJUnitWebConfig(PaymentControllerTest.TestWebSecurityConfig.class)
class PaymentControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private PaymentService paymentService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(paymentService);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("RBAC matrix on POST /api/payments/{id}/pay: 401 unauthenticated, BUYER_TENANT and OWNER allowed, others 403")
    void pay_accessMatrix_allowsBuyerTenantAndOwnerOnly() throws Exception {
        when(paymentService.pay(7L)).thenReturn(paidResponse(7L));

        EndpointSecurityAssertions.assertAccessMatrix(
                mvc,
                HttpMethod.POST,
                "/api/payments/7/pay",
                EnumSet.of(Role.BUYER_TENANT, Role.OWNER));
    }

    @Test
    @DisplayName("POST /api/payments/{id}/pay returns 200 OK with PAID PaymentResponse")
    void pay_validPayment_returns200() throws Exception {
        when(paymentService.pay(7L)).thenReturn(paidResponse(7L));

        mvc.perform(post("/api/payments/7/pay")
                        .with(csrf())
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.amount").value(15000.00))
                .andExpect(jsonPath("$.currency").value("EGP"))
                .andExpect(jsonPath("$.paidAt").isNotEmpty());
    }

    @Test
    @DisplayName("POST /api/payments/{id}/pay for non-party caller returns 403 ProblemDetail")
    void pay_nonPartyCaller_returns403() throws Exception {
        when(paymentService.pay(7L))
                .thenThrow(new ForbiddenOperationException("Caller is not a party to this payment's contract"));

        mvc.perform(post("/api/payments/7/pay")
                        .with(csrf())
                        .with(user("99").roles("OWNER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    @DisplayName("POST /api/payments/{id}/pay for unknown payment returns 404 ProblemDetail")
    void pay_unknownPayment_returns404() throws Exception {
        when(paymentService.pay(999L))
                .thenThrow(new ResourceNotFoundException("Payment 999 not found"));

        mvc.perform(post("/api/payments/999/pay")
                        .with(csrf())
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Resource Not Found"));
    }

    @Test
    @DisplayName("POST /api/payments/{id}/pay on already PAID payment returns 409 ProblemDetail")
    void pay_alreadyPaid_returns409() throws Exception {
        when(paymentService.pay(7L))
                .thenThrow(new InvalidStatusTransitionException("Invalid status transition from PAID to PAID"));

        mvc.perform(post("/api/payments/7/pay")
                        .with(csrf())
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"));
    }

    @Test
    @DisplayName("GET /api/payments requires authentication (401) and returns 200 OK PageResponse for authenticated user")
    void history_requiresAuthAndReturns200Page() throws Exception {
        mvc.perform(get("/api/payments").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        PageResponse<PaymentResponse> page = new PageResponse<>(List.of(paidResponse(7L)), 0, 20, 1, 1);
        when(paymentService.history(any(PaymentHistoryFilter.class), any(Pageable.class))).thenReturn(page);

        mvc.perform(get("/api/payments")
                        .param("status", "PAID")
                        .param("contractId", "42")
                        .param("from", "2026-12-01")
                        .param("to", "2027-01-01")
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("GET /api/payments rejects invalid status, bad ISO date, and size > 100 with 400 ProblemDetail")
    void history_invalidFiltersOrSizeOver100_returns400() throws Exception {
        mvc.perform(get("/api/payments")
                        .param("status", "BOGUS")
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mvc.perform(get("/api/payments")
                        .param("from", "not-a-date")
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mvc.perform(get("/api/payments")
                        .param("size", "101")
                        .with(user("20").roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(paymentService);
    }

    private static PaymentResponse paidResponse(Long id) {
        return new PaymentResponse(
                id,
                42L,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2026, 12, 1),
                new BigDecimal("15000.00"),
                Currency.EGP,
                PaymentStatus.PAID,
                Instant.parse("2026-12-15T14:30:00Z"));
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
        PaymentService paymentService() {
            return mock(PaymentService.class);
        }

        @Bean
        PaymentController paymentController(PaymentService paymentService) {
            return new PaymentController(paymentService);
        }

        @Bean
        GlobalExceptionHandler globalExceptionHandler() {
            return new GlobalExceptionHandler();
        }
    }
}
