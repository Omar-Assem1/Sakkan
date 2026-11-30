package com.sakan.lead.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.common.response.PageResponse;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.dto.LeadResponse;
import com.sakan.lead.service.LeadService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/leads")
@Tag(name = "Leads", description = "Owner and agent leads inbox and status management (FR-40)")
public class LeadController {

    private final LeadService leadService;
    private final CurrentUserProvider currentUser;

    public LeadController(LeadService leadService, CurrentUserProvider currentUser) {
        this.leadService = leadService;
        this.currentUser = currentUser;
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
}
