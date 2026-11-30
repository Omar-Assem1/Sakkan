import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { PageResponse } from '../../properties/models/property.model';
import { AdminRole, AdminUserResponse } from '../models/admin-user.models';

export interface AdminUserFilters { q?: string | null; role?: AdminRole | null; enabled?: boolean | null; sort?: string | null; }
export interface CreateMaintenanceStaffRequest { username: string; email: string; phone: string; password: string; }

@Injectable({ providedIn: 'root' })
export class AdminUserService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/admin/users';

  list(filters: AdminUserFilters = {}, page = 0, size = 10): Observable<PageResponse<AdminUserResponse>> {
    let params = new HttpParams().set('page', page).set('size', size);
    const q = filters.q?.trim();
    if (q) params = params.set('q', q);
    if (filters.role) params = params.set('role', filters.role);
    if (filters.enabled !== null && filters.enabled !== undefined) params = params.set('enabled', filters.enabled);
    if (filters.sort) params = params.set('sort', filters.sort);
    return this.http.get<PageResponse<AdminUserResponse>>(this.url, { params });
  }

  grantRole(id: number, role: AdminRole): Observable<AdminUserResponse> {
    return this.http.post<AdminUserResponse>(`${this.url}/${id}/roles`, { role });
  }

  createStaff(request: CreateMaintenanceStaffRequest): Observable<AdminUserResponse> {
    return this.http.post<AdminUserResponse>(this.url, request);
  }

  revokeRole(id: number, role: AdminRole): Observable<AdminUserResponse> {
    return this.http.delete<AdminUserResponse>(`${this.url}/${id}/roles/${role}`);
  }
}
