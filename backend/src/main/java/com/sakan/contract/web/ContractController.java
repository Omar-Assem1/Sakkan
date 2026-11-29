package com.sakan.contract.web;

import java.net.URI;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.service.ContractService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * REST endpoints for rental contracts (FR-30, FR-31).
 *
 * <p>Validates DTOs and enforces role access at the web boundary; ownership and business rules live
 * inside {@link ContractService}. Never injects repositories and never returns entities.
 */
@RestController
@RequestMapping("/api/contracts")
@Tag(name = "Contracts", description = "Rental contract creation and management (FR-30, FR-31)")
public class ContractController {

    private static final String CONFLICT_ERROR_URI = "https://api.sakan.com/errors/contract-conflict";

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    @Operation(
            summary = "Create a DRAFT rental contract from an accepted offer",
            description = "Converts an ACCEPTED offer into a DRAFT rental contract. Restricted to the property OWNER or assigned AGENT; enforces one contract per offer."
    )
    @ApiResponse(responseCode = "201", description = "Draft contract created successfully")
    @ApiResponse(responseCode = "400", description = "Invalid request body or contract dates")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "Caller is not an OWNER/AGENT or does not manage the offer's property")
    @ApiResponse(responseCode = "404", description = "Offer not found")
    @ApiResponse(responseCode = "409", description = "Offer is not ACCEPTED or already has a contract")
    @PostMapping
    @PreAuthorize("hasAnyRole('OWNER', 'AGENT')")
    public ResponseEntity<ContractResponse> createFromOffer(@Valid @RequestBody CreateContractRequest request) {
        ContractResponse created = contractService.createFromOffer(request);
        URI location = created.id() != null
                ? URI.create("/api/contracts/" + created.id())
                : URI.create("/api/contracts");
        return ResponseEntity.created(location).body(created);
    }

    /** Maps contract conflict states (non-accepted offer or duplicate contract for offer) to HTTP 409. */
    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleContractConflict(IllegalStateException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, ex.getMessage() != null ? ex.getMessage() : "Contract conflict");
        problem.setTitle("Conflict");
        problem.setType(URI.create(CONFLICT_ERROR_URI));
        problem.setProperty("timestamp", Instant.now());
        if (request != null) {
            problem.setInstance(URI.create(request.getRequestURI()));
        }
        return problem;
    }
}
