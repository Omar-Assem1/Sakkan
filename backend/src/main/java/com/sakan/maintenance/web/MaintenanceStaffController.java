package com.sakan.maintenance.web;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.maintenance.dto.MaintenanceStaffOptionResponse;
import com.sakan.maintenance.service.MaintenanceTicketService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Maintenance Tickets", description = "Submit and manage property maintenance tickets (FR-35, FR-36, FR-37)")
@RestController
@RequestMapping("/api/maintenance/staff")
public class MaintenanceStaffController {

    private final MaintenanceTicketService ticketService;

    public MaintenanceStaffController(MaintenanceTicketService ticketService) {
        this.ticketService = ticketService;
    }

    @Operation(
            summary = "List assignable maintenance staff",
            description = "Returns enabled MAINTENANCE_STAFF users (id and username only) sorted alphabetically for ticket assignment.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Enabled maintenance staff list returned"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Caller must hold OWNER, AGENT, or ADMIN role")
    })
    @PreAuthorize("hasAnyRole('OWNER', 'AGENT', 'ADMIN')")
    @GetMapping
    public ResponseEntity<List<MaintenanceStaffOptionResponse>> listAvailableStaff() {
        return ResponseEntity.ok(ticketService.listAvailableStaff());
    }
}
