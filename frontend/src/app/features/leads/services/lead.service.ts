import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RecordLeadResponse } from '../models/lead.model';

@Injectable({ providedIn: 'root' })
export class LeadService {
  private readonly http = inject(HttpClient);

  recordWhatsAppLead(propertyId: number): Observable<RecordLeadResponse> {
    return this.http.post<RecordLeadResponse>('/api/leads', { propertyId });
  }
}
