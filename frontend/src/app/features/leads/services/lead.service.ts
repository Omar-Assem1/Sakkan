import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { LeadPageResponse, LeadResponse, LeadStatus, RecordLeadResponse } from '../models/lead.model';

@Injectable({
  providedIn: 'root',
})
export class LeadService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/leads';

  getLeads(status?: LeadStatus | null, page = 0, size = 10): Observable<LeadPageResponse> {
    let params = new HttpParams()
      .set('page', page.toString())
      .set('size', size.toString());
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<LeadPageResponse>(this.baseUrl, { params });
  }

  updateLeadStatus(id: number, status: LeadStatus): Observable<LeadResponse> {
    return this.http.patch<LeadResponse>(`${this.baseUrl}/${id}/status`, { status });
  }

  recordWhatsAppLead(propertyId: number): Observable<RecordLeadResponse> {
    return this.http.post<RecordLeadResponse>(this.baseUrl, { propertyId });
  }
}
