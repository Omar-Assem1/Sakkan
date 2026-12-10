package com.sakan.contract.web;

import java.net.URI;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.common.response.PageResponse;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.service.ContractService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * REST endpoints for rental contracts (FR-30, FR-31, FR-32).
 *
 * <p>Validates DTOs and enforces role access at the web boundary; ownership and business rules live
 * inside {@link ContractService}. Never injects repositories and never returns entities.
 */
@RestController
@RequestMapping("/api/contracts")
@Tag(name = "Contracts", description = "Rental contract creation, activation, and management (FR-30, FR-31, FR-32)")
public class ContractController {

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    @Operation(
            summary = "List rental contracts scoped to the caller's role",
            description = "Returns paginated contracts sorted newest first. BUYER_TENANT sees contracts where they are "
                    + "tenant; OWNER and AGENT see contracts for properties they own or manage; ADMIN sees all contracts. "
                    + "Supports optional status filter (DRAFT, ACTIVE, COMPLETED, TERMINATED) and page/size pagination "
                    + "(default page=0, size=20, max size=100)."
    )
    @ApiResponse(responseCode = "200", description = "Paginated contracts list")
    @ApiResponse(responseCode = "400", description = "Invalid status filter or pagination parameters (page < 0 or size > 100)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "Caller role is not allowed to list contracts")
    @GetMapping
    @PreAuthorize("hasAnyRole('BUYER_TENANT', 'OWNER', 'AGENT', 'ADMIN')")
    public ResponseEntity<PageResponse<ContractResponse>> list(
            @Parameter(description = "Optional contract status filter (DRAFT, ACTIVE, COMPLETED, TERMINATED)")
            @RequestParam(required = false) String status,
            @Parameter(description = "Zero-based page index (default 0)")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size (default 20, max 100)")
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > ContractService.MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + ContractService.MAX_PAGE_SIZE);
        }
        ContractStatus parsedStatus = ContractService.parseStatus(status);
        return ResponseEntity.ok(contractService.list(parsedStatus, PageRequest.of(page, size)));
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

    @Operation(
            summary = "Activate a DRAFT rental contract and generate its monthly payment schedule",
            description = "Transitions a DRAFT contract to ACTIVE and atomically creates its monthly payment "
                    + "schedule in the same transaction (FR-32). Restricted to the property OWNER or assigned "
                    + "AGENT of this specific property (any other owner/agent receives 403). Acquires a "
                    + "pessimistic write lock so concurrent or repeated activations cleanly return 409 Conflict "
                    + "without duplicating payments. Schedule rules: (1) full months n = MONTHS.between(startDate, endDate); "
                    + "(2) if startDate.plusMonths(n) < endDate, adds one additional full-rent installment (no proration) "
                    + "with periodEnd capped at endDate; (3) each periodStart = startDate.plusMonths(i) (no month-end "
                    + "drift, e.g. 31 Jan -> 28 Feb -> 31 Mar -> 30 Apr), periodEnd = min(startDate.plusMonths(i+1) - 1 day, endDate), "
                    + "and dueDate = periodStart; (4) all installments start PENDING with amount = monthlyRent, "
                    + "currency = contract currency, and paidAt = null. Contracts whose startDate is already in the "
                    + "past at activation time are still allowed to activate; their installments start PENDING "
                    + "and are subsequently marked OVERDUE by the scheduled overdue job (SCRUM-169)."
    )
    @ApiResponse(responseCode = "200", description = "Contract activated and payment schedule created")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "Caller is not an OWNER/AGENT or does not manage the contract's property")
    @ApiResponse(responseCode = "404", description = "Contract not found")
    @ApiResponse(responseCode = "409", description = "Contract is not in DRAFT status (e.g., already ACTIVE)")
    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAnyRole('OWNER', 'AGENT')")
    public ResponseEntity<ContractResponse> activate(@PathVariable Long id) {
        return ResponseEntity.ok(contractService.activate(id));
    }
}
