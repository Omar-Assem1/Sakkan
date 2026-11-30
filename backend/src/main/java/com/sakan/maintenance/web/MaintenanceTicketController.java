package com.sakan.maintenance.web;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.common.security.CurrentUserProvider;
import com.sakan.maintenance.dto.AssignMaintenanceTicketRequest;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.service.MaintenanceTicketService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "Maintenance Tickets", description = "Submit and manage property maintenance tickets (FR-35, FR-36, FR-37)")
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

    @Operation(
            summary = "Assign or reassign a maintenance ticket",
            description = "Assigns an OPEN ticket (or reassigns an ASSIGNED ticket to a different staff member) to an enabled MAINTENANCE_STAFF user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ticket assigned with status ASSIGNED"),
            @ApiResponse(responseCode = "400", description = "Invalid staffId or target user is disabled / not MAINTENANCE_STAFF"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Caller is not the property owner, assigned agent, or ADMIN"),
            @ApiResponse(responseCode = "404", description = "Maintenance ticket or target staff user not found"),
            @ApiResponse(responseCode = "409", description = "Ticket status does not allow assignment or already assigned to the same staff member")
    })
    @PreAuthorize("hasAnyRole('OWNER', 'AGENT', 'ADMIN')")
    @PatchMapping("/{id}/assign")
    public ResponseEntity<MaintenanceTicketResponse> assignTicket(
            @PathVariable("id") Long id,
            @Valid @RequestBody AssignMaintenanceTicketRequest request) {
        return ResponseEntity.ok(ticketService.assignTicket(id, request, currentUserProvider.require()));
    }

    @Operation(
            summary = "Start work on an assigned maintenance ticket",
            description = "Transitions an ASSIGNED maintenance ticket to IN_PROGRESS. Restricted to the assigned MAINTENANCE_STAFF member.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ticket transitioned to IN_PROGRESS"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Caller is not the assigned MAINTENANCE_STAFF member"),
            @ApiResponse(responseCode = "404", description = "Maintenance ticket not found"),
            @ApiResponse(responseCode = "409", description = "Ticket status does not allow starting work")
    })
    @PreAuthorize("hasRole('MAINTENANCE_STAFF')")
    @PatchMapping("/{id}/start")
    public ResponseEntity<MaintenanceTicketResponse> startTicket(@PathVariable("id") Long id) {
        return ResponseEntity.ok(ticketService.startTicket(id, currentUserProvider.require()));
    }

    @Operation(
            summary = "Resolve an in-progress maintenance ticket",
            description = "Transitions an IN_PROGRESS maintenance ticket to RESOLVED. Restricted to the assigned MAINTENANCE_STAFF member.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ticket transitioned to RESOLVED"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Caller is not the assigned MAINTENANCE_STAFF member"),
            @ApiResponse(responseCode = "404", description = "Maintenance ticket not found"),
            @ApiResponse(responseCode = "409", description = "Ticket status does not allow resolving")
    })
    @PreAuthorize("hasRole('MAINTENANCE_STAFF')")
    @PatchMapping("/{id}/resolve")
    public ResponseEntity<MaintenanceTicketResponse> resolveTicket(@PathVariable("id") Long id) {
        return ResponseEntity.ok(ticketService.resolveTicket(id, currentUserProvider.require()));
    }
}
