import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  PaymentHistoryFilters,
  PaymentPageResponse,
  PaymentResponse,
} from '../models/payment.model';

@Injectable({ providedIn: 'root' })
export class PaymentService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/payments';

  list(filters: PaymentHistoryFilters = {}): Observable<PaymentPageResponse> {
    let params = new HttpParams();
    if (filters.status != null) {
      params = params.set('status', filters.status);
    }
    if (filters.contractId != null) {
      params = params.set('contractId', String(filters.contractId));
    }
    if (filters.from != null && filters.from.trim().length > 0) {
      params = params.set('from', filters.from.trim());
    }
    if (filters.to != null && filters.to.trim().length > 0) {
      params = params.set('to', filters.to.trim());
    }
    if (filters.page != null) {
      params = params.set('page', String(filters.page));
    }
    if (filters.size != null) {
      params = params.set('size', String(filters.size));
    }
    return this.http.get<PaymentPageResponse>(this.baseUrl, { params });
  }

  pay(id: number): Observable<PaymentResponse> {
    return this.http.post<PaymentResponse>(`${this.baseUrl}/${id}/pay`, null);
  }
}
