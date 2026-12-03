package com.sakan.lead.web;

import java.net.URI;
import java.net.URISyntaxException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.common.response.PageResponse;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.dto.LeadResponse;
import com.sakan.lead.dto.RecordLeadRequest;
import com.sakan.lead.dto.RecordLeadResponse;
import com.sakan.lead.dto.UpdateLeadStatusRequest;
import com.sakan.lead.exception.LeadContactUnavailableException;
import com.sakan.lead.service.LeadService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/leads")
@Tag(name = "Leads", description = "Lead capture, owner and agent leads inbox, and status management")
public class LeadController {

    private final LeadService leadService;
    private final CurrentUserProvider currentUser;

    public LeadController(LeadService leadService, CurrentUserProvider currentUser) {
        this.leadService = leadService;
        this.currentUser = currentUser;
    }

    @PostMapping
    @Operation(summary = "Record a WhatsApp contact", description = "Persists a NEW lead for a published listing and returns its WhatsApp deep link.")
    @ApiResponse(responseCode = "201", description = "Lead recorded")
    @ApiResponse(responseCode = "400", description = "Invalid property ID")
    @ApiResponse(responseCode = "404", description = "Published listing not found")
    @ApiResponse(responseCode = "409", description = "Listing has no valid contact phone")
    public ResponseEntity<RecordLeadResponse> record(@Valid @RequestBody RecordLeadRequest request) {
        Long visitorId = currentUser.find().map(user -> user.id()).orElse(null);
        RecordLeadResponse response = leadService.record(request.propertyId(), visitorId);
        return ResponseEntity.created(URI.create("/api/leads/" + response.leadId())).body(response);
    }

    @Operation(
            summary = "List leads inbox for owner or agent",
            description = "Returns paginated leads for listings owned by or assigned to the authenticated owner/agent"
    )
    @ApiResponse(responseCode = "200", description = "Leads inbox returned successfully")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "Owner or agent role required")
    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER', 'AGENT')")
    public PageResponse<LeadResponse> listInbox(
            @Parameter(description = "Optional lead status filter (NEW, CONTACTED, CLOSED)")
            @RequestParam(name = "status", required = false) LeadStatus status,
            @Parameter(description = "Page number (0-indexed)")
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size (1 to 50)")
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return leadService.listInbox(currentUser.require(), status, page, size);
    }

    @Operation(
            summary = "Update lead status",
            description = "Transitions a lead's status (NEW -> CONTACTED -> CLOSED) for a listing owned or managed by the actor"
    )
    @ApiResponse(responseCode = "200", description = "Lead status updated successfully")
    @ApiResponse(responseCode = "400", description = "Invalid request body")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "Owner or agent of the listing required")
    @ApiResponse(responseCode = "404", description = "Lead not found")
    @ApiResponse(responseCode = "409", description = "Invalid lead status transition")
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('OWNER', 'AGENT')")
    public LeadResponse updateStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateLeadStatusRequest request) {
        return leadService.updateStatus(id, request.status(), currentUser.require());
    }

    @ExceptionHandler(LeadContactUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleContactUnavailable(
            LeadContactUnavailableException exception, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        problem.setTitle("Conflict");
        problem.setType(URI.create("https://api.sakan.com/errors/lead-contact-unavailable"));
        try {
            problem.setInstance(new URI(request.getRequestURI()));
        } catch (URISyntaxException ignored) {
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }
}
