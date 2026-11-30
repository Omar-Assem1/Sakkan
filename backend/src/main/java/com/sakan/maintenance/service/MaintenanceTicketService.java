package com.sakan.maintenance.service;

import com.sakan.common.security.AuthenticatedUser;
import com.sakan.maintenance.dto.AssignMaintenanceTicketRequest;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;

public interface MaintenanceTicketService {

    MaintenanceTicketResponse submitTicket(CreateMaintenanceTicketRequest request, AuthenticatedUser actor);

    MaintenanceTicketResponse assignTicket(Long ticketId, AssignMaintenanceTicketRequest request, AuthenticatedUser actor);

    MaintenanceTicketResponse startTicket(Long ticketId, AuthenticatedUser actor);

    MaintenanceTicketResponse resolveTicket(Long ticketId, AuthenticatedUser actor);
}
