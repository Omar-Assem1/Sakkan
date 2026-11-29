package com.sakan.contract.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.sakan.common.exception.ContractConflictException;
import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.GlobalExceptionHandler;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.service.ContractService;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@ExtendWith(MockitoExtension.class)
class ContractControllerTest {

    @Mock
    private ContractService contractService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new ContractController(contractService))
                .setValidator(validator)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/contracts returns 201 Created with Location header and ContractResponse body")
    void createFromOffer_validRequest_returns201Created() throws Exception {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusMonths(12);
        Instant now = Instant.now();

        ContractResponse response = new ContractResponse(
                7L, 100L, 50L, 10L, 20L,
                start, end, new BigDecimal("15000.00"), "EGP",
                ContractStatus.DRAFT, now, now);

        when(contractService.createFromOffer(any(CreateContractRequest.class))).thenReturn(response);

        String body = """
                {
                  "offerId": 100,
                  "startDate": "%s",
                  "endDate": "%s"
                }
                """.formatted(start, end);

        mvc.perform(post("/api/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/contracts/7"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.offerId").value(100))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.monthlyRent").value(15000.00))
                .andExpect(jsonPath("$.currency").value("EGP"));
    }

    @Test
    @DisplayName("POST /api/contracts with missing fields returns 400 Validation Failed ProblemDetail")
    void createFromOffer_missingFields_returns400() throws Exception {
        mvc.perform(post("/api/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Validation Failed"));
    }

    @Test
    @DisplayName("POST /api/contracts with invalid dates returns 400 Bad Request ProblemDetail")
    void createFromOffer_invalidDates_returns400() throws Exception {
        LocalDate start = LocalDate.now().plusDays(5);

        when(contractService.createFromOffer(any(CreateContractRequest.class)))
                .thenThrow(new IllegalArgumentException("endDate must be after startDate"));

        String body = """
                {
                  "offerId": 100,
                  "startDate": "%s",
                  "endDate": "%s"
                }
                """.formatted(start, start);

        mvc.perform(post("/api/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("endDate must be after startDate"));
    }

    @Test
    @DisplayName("POST /api/contracts by non-owner returns 403 Forbidden ProblemDetail")
    void createFromOffer_notOwnerOrAgent_returns403() throws Exception {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusMonths(6);

        when(contractService.createFromOffer(any(CreateContractRequest.class)))
                .thenThrow(new ForbiddenOperationException("Only the property owner or assigned agent can create a contract"));

        String body = """
                {
                  "offerId": 100,
                  "startDate": "%s",
                  "endDate": "%s"
                }
                """.formatted(start, end);

        mvc.perform(post("/api/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("POST /api/contracts for missing offer returns 404 Not Found ProblemDetail")
    void createFromOffer_offerNotFound_returns404() throws Exception {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusMonths(6);

        when(contractService.createFromOffer(any(CreateContractRequest.class)))
                .thenThrow(new ResourceNotFoundException("Offer 999 not found"));

        String body = """
                {
                  "offerId": 999,
                  "startDate": "%s",
                  "endDate": "%s"
                }
                """.formatted(start, end);

        mvc.perform(post("/api/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("POST /api/contracts for duplicate offer returns 409 Conflict ProblemDetail")
    void createFromOffer_duplicateOffer_returns409() throws Exception {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusMonths(6);

        when(contractService.createFromOffer(any(CreateContractRequest.class)))
                .thenThrow(new ContractConflictException("A contract already exists for offer 100"));

        String body = """
                {
                  "offerId": 100,
                  "startDate": "%s",
                  "endDate": "%s"
                }
                """.formatted(start, end);

        mvc.perform(post("/api/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("A contract already exists for offer 100"));
    }

    @Test
    @DisplayName("POST /api/contracts for non-ACCEPTED offer returns 409 Conflict ProblemDetail")
    void createFromOffer_nonAcceptedOffer_returns409() throws Exception {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusMonths(6);

        when(contractService.createFromOffer(any(CreateContractRequest.class)))
                .thenThrow(new ContractConflictException("Contract can only be created from an ACCEPTED offer"));

        String body = """
                {
                  "offerId": 100,
                  "startDate": "%s",
                  "endDate": "%s"
                }
                """.formatted(start, end);

        mvc.perform(post("/api/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Contract can only be created from an ACCEPTED offer"));
    }
}
