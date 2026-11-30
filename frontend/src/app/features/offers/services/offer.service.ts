import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CreateOfferRequest,
  Offer,
  OfferAction,
  OfferCurrency,
  OfferResponse,
} from '../models/offer.model';

@Injectable({ providedIn: 'root' })
export class OfferService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/offers';

  getMyOffers(): Observable<Offer[]> {
    return this.http.get<Offer[]>(`${this.baseUrl}/my`);
  }

  createOffer(
    propertyId: number,
    amount: number,
    currency: OfferCurrency,
    message: string,
    expiresAt?: string,
  ): Observable<Offer> {
    return this.submitOffer({
      propertyId,
      amount,
      currency,
      message: message || undefined,
      expiresAt,
    });
  }

  submitOffer(request: CreateOfferRequest): Observable<OfferResponse> {
    return this.http.post<OfferResponse>(this.baseUrl, request);
  }

  counter(id: number, action: OfferAction): Observable<Offer> {
    return this.http.patch<Offer>(`${this.baseUrl}/${id}/counter`, action);
  }

  accept(id: number): Observable<Offer> {
    return this.http.patch<Offer>(`${this.baseUrl}/${id}/accept`, {});
  }

  reject(id: number): Observable<Offer> {
    return this.http.patch<Offer>(`${this.baseUrl}/${id}/reject`, {});
  }
}