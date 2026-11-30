package com.sakan.maintenance.service;

import com.sakan.common.security.AuthenticatedUser;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;

public interface MaintenanceTicketService {

    MaintenanceTicketResponse submitTicket(CreateMaintenanceTicketRequest request, AuthenticatedUser actor);
}
