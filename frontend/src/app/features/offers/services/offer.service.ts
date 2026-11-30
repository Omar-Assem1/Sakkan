import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CreateOfferRequest, OfferResponse } from '../models/offer.model';

@Injectable({
  providedIn: 'root',
})
export class OfferService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/offers';

  submitOffer(request: CreateOfferRequest): Observable<OfferResponse> {
    return this.http.post<OfferResponse>(this.baseUrl, request);
  }
}
