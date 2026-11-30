package com.sakan.maintenance.web;

import java.net.URI;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.dto.AssignMaintenanceTicketRequest;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketHistoryResponse;
import com.sakan.maintenance.dto.MaintenanceTicketQuery;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;
import com.sakan.maintenance.dto.MaintenanceTicketSortBy;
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

    @Operation(
            summary = "List maintenance tickets in caller scope",
            description = "Returns a paginated, filterable list of maintenance tickets scoped to the authenticated user's role.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated maintenance tickets returned"),
            @ApiResponse(responseCode = "400", description = "Invalid filter, sort, or pagination query parameter"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Caller is not authorized or requested an out-of-scope propertyId")
    })
    @PreAuthorize("hasAnyRole('BUYER_TENANT', 'OWNER', 'AGENT', 'MAINTENANCE_STAFF', 'ADMIN')")
    @GetMapping
    public ResponseEntity<PageResponse<MaintenanceTicketResponse>> listTickets(
            @RequestParam(name = "propertyId", required = false) Long propertyId,
            @RequestParam(name = "status", required = false) TicketStatus status,
            @RequestParam(name = "priority", required = false) TicketPriority priority,
            @RequestParam(name = "category", required = false) TicketCategory category,
            @RequestParam(name = "sortBy", defaultValue = "CREATED_AT") MaintenanceTicketSortBy sortBy,
            @RequestParam(name = "sortDir", defaultValue = "DESC") Sort.Direction sortDir,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        MaintenanceTicketQuery query = new MaintenanceTicketQuery(
                propertyId, status, priority, category, sortBy, sortDir, page, size);
        return ResponseEntity.ok(ticketService.listTickets(query, currentUserProvider.require()));
    }

    @Operation(
            summary = "Get a maintenance ticket by ID",
            description = "Returns a single maintenance ticket if it is within the authenticated user's role visibility scope.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Maintenance ticket returned"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Ticket is outside the caller's visibility scope"),
            @ApiResponse(responseCode = "404", description = "Maintenance ticket not found")
    })
    @PreAuthorize("hasAnyRole('BUYER_TENANT', 'OWNER', 'AGENT', 'MAINTENANCE_STAFF', 'ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<MaintenanceTicketResponse> getTicketById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(ticketService.getTicketById(id, currentUserProvider.require()));
    }

    @Operation(
            summary = "Get status transition history for a maintenance ticket",
            description = "Returns the chronological audit trail of status transitions for a ticket in descending occurredAt, id order.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Maintenance ticket history returned"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Ticket is outside the caller's visibility scope"),
            @ApiResponse(responseCode = "404", description = "Maintenance ticket not found")
    })
    @PreAuthorize("hasAnyRole('BUYER_TENANT', 'OWNER', 'AGENT', 'MAINTENANCE_STAFF', 'ADMIN')")
    @GetMapping("/{id}/history")
    public ResponseEntity<List<MaintenanceTicketHistoryResponse>> getTicketHistory(@PathVariable("id") Long id) {
        return ResponseEntity.ok(ticketService.getTicketHistory(id, currentUserProvider.require()));
    }
}
