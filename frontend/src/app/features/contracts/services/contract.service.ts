import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ContractListQuery,
  ContractPageResponse,
  ContractResponse,
  CreateContractRequest,
  OfferSummary,
} from '../models/contract.model';

@Injectable({ providedIn: 'root' })
export class ContractService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/contracts';

  list(query: ContractListQuery = {}): Observable<ContractPageResponse> {
    let params = new HttpParams();
    if (query.status != null) {
      params = params.set('status', query.status);
    }
    if (query.page != null) {
      params = params.set('page', String(query.page));
    }
    if (query.size != null) {
      params = params.set('size', String(query.size));
    }
    return this.http.get<ContractPageResponse>(this.baseUrl, { params });
  }

  create(payload: CreateContractRequest): Observable<ContractResponse> {
    return this.http.post<ContractResponse>(this.baseUrl, payload);
  }

  activate(id: number): Observable<ContractResponse> {
    return this.http.post<ContractResponse>(`${this.baseUrl}/${id}/activate`, null);
  }

  getMyOffers(): Observable<OfferSummary[]> {
    return this.http.get<OfferSummary[]>('/api/offers/my');
  }
}
