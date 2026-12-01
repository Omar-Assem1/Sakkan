import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AssignMaintenanceTicketRequest,
  CreateMaintenanceTicketRequest,
  MaintenanceStaffOptionResponse,
  MaintenanceTicketHistoryResponse,
  MaintenanceTicketQuery,
  MaintenanceTicketResponse,
  PageResponse,
} from '../models/maintenance.model';

@Injectable({ providedIn: 'root' })
export class MaintenanceService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/maintenance/tickets';

  createTicket(payload: CreateMaintenanceTicketRequest): Observable<MaintenanceTicketResponse> {
    return this.http.post<MaintenanceTicketResponse>(this.baseUrl, payload);
  }

  listTickets(
    query: MaintenanceTicketQuery = {},
  ): Observable<PageResponse<MaintenanceTicketResponse>> {
    let params = new HttpParams();
    if (query.propertyId != null) {
      params = params.set('propertyId', String(query.propertyId));
    }
    if (query.status != null) {
      params = params.set('status', query.status);
    }
    if (query.priority != null) {
      params = params.set('priority', query.priority);
    }
    if (query.category != null) {
      params = params.set('category', query.category);
    }
    if (query.sortBy != null) {
      params = params.set('sortBy', query.sortBy);
    }
    if (query.sortDir != null) {
      params = params.set('sortDir', query.sortDir);
    }
    if (query.page != null) {
      params = params.set('page', String(query.page));
    }
    if (query.size != null) {
      params = params.set('size', String(query.size));
    }
    return this.http.get<PageResponse<MaintenanceTicketResponse>>(this.baseUrl, { params });
  }

  getTicketById(id: number): Observable<MaintenanceTicketResponse> {
    return this.http.get<MaintenanceTicketResponse>(`${this.baseUrl}/${id}`);
  }

  getTicketHistory(id: number): Observable<MaintenanceTicketHistoryResponse[]> {
    return this.http.get<MaintenanceTicketHistoryResponse[]>(`${this.baseUrl}/${id}/history`);
  }

  assignTicket(
    id: number,
    payload: AssignMaintenanceTicketRequest,
  ): Observable<MaintenanceTicketResponse> {
    return this.http.patch<MaintenanceTicketResponse>(`${this.baseUrl}/${id}/assign`, payload);
  }

  startTicket(id: number): Observable<MaintenanceTicketResponse> {
    return this.http.patch<MaintenanceTicketResponse>(`${this.baseUrl}/${id}/start`, {});
  }

  resolveTicket(id: number): Observable<MaintenanceTicketResponse> {
    return this.http.patch<MaintenanceTicketResponse>(`${this.baseUrl}/${id}/resolve`, {});
  }

  listAvailableStaff(): Observable<MaintenanceStaffOptionResponse[]> {
    return this.http.get<MaintenanceStaffOptionResponse[]>('/api/maintenance/staff');
  }
}
