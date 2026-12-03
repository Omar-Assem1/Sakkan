package com.sakan.maintenance.service;

import java.util.List;

import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.maintenance.dto.AssignMaintenanceTicketRequest;
import com.sakan.maintenance.dto.CreateMaintenanceTicketRequest;
import com.sakan.maintenance.dto.MaintenanceStaffOptionResponse;
import com.sakan.maintenance.dto.MaintenanceTicketHistoryResponse;
import com.sakan.maintenance.dto.MaintenanceTicketQuery;
import com.sakan.maintenance.dto.MaintenanceTicketResponse;

public interface MaintenanceTicketService {

    MaintenanceTicketResponse submitTicket(CreateMaintenanceTicketRequest request, AuthenticatedUser actor);

    MaintenanceTicketResponse assignTicket(Long ticketId, AssignMaintenanceTicketRequest request, AuthenticatedUser actor);

    MaintenanceTicketResponse startTicket(Long ticketId, AuthenticatedUser actor);

    MaintenanceTicketResponse resolveTicket(Long ticketId, AuthenticatedUser actor);

    PageResponse<MaintenanceTicketResponse> listTickets(MaintenanceTicketQuery query, AuthenticatedUser actor);

    MaintenanceTicketResponse getTicketById(Long ticketId, AuthenticatedUser actor);

    List<MaintenanceTicketHistoryResponse> getTicketHistory(Long ticketId, AuthenticatedUser actor);

    List<MaintenanceStaffOptionResponse> listAvailableStaff();
}
