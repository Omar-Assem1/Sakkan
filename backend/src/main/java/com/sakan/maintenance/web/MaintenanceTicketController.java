package com.sakan.maintenance.web;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.common.security.CurrentUserProvider;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.service.MaintenanceTicketService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "Maintenance Tickets", description = "Submit and track property maintenance tickets (FR-35)")
@RestController
@RequestMapping("/api/maintenance/tickets")
public class MaintenanceTicketController {

    private final MaintenanceTicketService ticketService;
    private final CurrentUserProvider currentUserProvider;

    public MaintenanceTicketController(
            MaintenanceTicketService ticketService,
            CurrentUserProvider currentUserProvider) {
        this.ticketService = ticketService;
        this.currentUserProvider = currentUserProvider;
    }

    @Operation(
            summary = "Submit a maintenance ticket",
            description = "Creates an OPEN maintenance ticket for a property on which the authenticated tenant holds an ACTIVE rental contract.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Maintenance ticket created with status OPEN"),
            @ApiResponse(responseCode = "400", description = "Validation error or invalid enum value"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Caller is not a BUYER_TENANT or has no ACTIVE contract on the property")
    })
    @PreAuthorize("hasRole('BUYER_TENANT')")
    @PostMapping
    public ResponseEntity<MaintenanceTicketResponse> submitTicket(
            @Valid @RequestBody CreateMaintenanceTicketRequest request) {
        // Uses CurrentUserProvider (not @AuthenticationPrincipal) because SecurityConfig binds Jwt/UserDetails principals.
        MaintenanceTicketResponse created = ticketService.submitTicket(request, currentUserProvider.require());
        URI location = URI.create("/api/maintenance/tickets/" + created.id());
        return ResponseEntity.created(location).body(created);
    }
}
