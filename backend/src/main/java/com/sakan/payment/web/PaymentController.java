package com.sakan.payment.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.common.response.PageResponse;
import com.sakan.payment.dto.PaymentHistoryFilter;
import com.sakan.payment.dto.PaymentResponse;
import com.sakan.payment.service.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * REST endpoints for recording simulated rental payments and querying payment history (FR-33,
 * FR-34).
 *
 * <p>Validates query parameters and enforces role access at the web boundary; ownership checks and
 * scoping live inside {@link PaymentService}. Never injects repositories and never returns
 * entities.
 */
@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "Rental payment recording and payment history (FR-33, FR-34)")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Operation(
            summary = "Record a simulated payment for a PENDING or OVERDUE installment",
            description = "Transitions a PENDING or OVERDUE payment to PAID and sets paidAt using the server's UTC clock "
                    + "(FR-33). Simulated payment: accepts no request body and no card or bank details. Restricted to "
                    + "BUYER_TENANT or OWNER users who are a party to that payment's contract (403 otherwise; 404 if "
                    + "not found). Acquires a PESSIMISTIC_WRITE row lock so concurrent or repeated pay requests "
                    + "cleanly return 409 Conflict without double-paying. Does not re-check contract status. "
                    + "Publishes a StatusChangedEvent on transition. Note: 'today' for overdue detection and 'paidAt' "
                    + "timestamps are always computed in UTC."
    )
    @ApiResponse(responseCode = "200", description = "Payment recorded as PAID")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "Caller is not a BUYER_TENANT/OWNER or is not a party to this payment's contract")
    @ApiResponse(responseCode = "404", description = "Payment not found")
    @ApiResponse(responseCode = "409", description = "Payment is already PAID")
    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAnyRole('BUYER_TENANT', 'OWNER')")
    public ResponseEntity<PaymentResponse> pay(@PathVariable Long id) {
        return ResponseEntity.ok(paymentService.pay(id));
    }

    @Operation(
            summary = "Query paginated payment history with role scoping and optional filters",
            description = "Returns paginated rental payments sorted by dueDate ASC (FR-34). Role scoping: BUYER_TENANT "
                    + "sees only payments for contracts where they are tenant; OWNER and AGENT see only payments for "
                    + "contracts they own or manage; ADMIN sees all payments. Filtering by a contractId outside the "
                    + "caller's scope returns an empty page (200 OK) without leaking contract existence. Optional "
                    + "filters: status (PENDING, PAID, OVERDUE), contractId, and inclusive ISO-8601 dueDate bounds "
                    + "'from' and 'to' (YYYY-MM-DD in UTC). Pagination defaults to page=0, size=20 (max size=100; "
                    + "size > 100 or invalid filters return 400). Overdue status is updated daily in UTC by an "
                    + "idempotent bulk job (property sakan.payments.overdue-cron, default '0 0 2 * * *' UTC) for "
                    + "PENDING payments strictly before UTC today (dueDate < today UTC; payments due today remain PENDING)."
    )
    @ApiResponse(responseCode = "200", description = "Paginated payment history")
    @ApiResponse(responseCode = "400", description = "Invalid filter value (status, ISO date, from > to, negative page, or size > 100)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<PageResponse<PaymentResponse>> history(
            @Parameter(description = "Optional payment status filter (PENDING, PAID, OVERDUE)")
            @RequestParam(required = false) String status,
            @Parameter(description = "Optional contract ID filter")
            @RequestParam(required = false) Long contractId,
            @Parameter(description = "Optional inclusive dueDate lower bound (ISO-8601 YYYY-MM-DD, UTC)")
            @RequestParam(required = false) String from,
            @Parameter(description = "Optional inclusive dueDate upper bound (ISO-8601 YYYY-MM-DD, UTC)")
            @RequestParam(required = false) String to,
            @Parameter(description = "Zero-based page index (default 0)")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size (default 20, max 100)")
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > PaymentService.MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + PaymentService.MAX_PAGE_SIZE);
        }
        PaymentHistoryFilter filter = PaymentHistoryFilter.fromRaw(status, contractId, from, to);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "dueDate"));
        return ResponseEntity.ok(paymentService.history(filter, pageable));
    }
}
