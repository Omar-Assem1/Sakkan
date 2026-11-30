import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Offer, OfferAction, OfferCurrency } from '../models/offer.model';

@Injectable({ providedIn: 'root' })
export class OfferService {
  private readonly http = inject(HttpClient);

  getMyOffers(): Observable<Offer[]> {
    return this.http.get<Offer[]>('/api/offers/my');
  }

  createOffer(propertyId: number, amount: number, currency: OfferCurrency, message: string, expiresAt?: string): Observable<Offer> {
    return this.http.post<Offer>('/api/offers', { propertyId, amount, currency, message: message || undefined, expiresAt });
  }

  counter(id: number, action: OfferAction): Observable<Offer> {
    return this.http.patch<Offer>(`/api/offers/${id}/counter`, action);
  }

  accept(id: number): Observable<Offer> {
    return this.http.patch<Offer>(`/api/offers/${id}/accept`, {});
  }

  reject(id: number): Observable<Offer> {
    return this.http.patch<Offer>(`/api/offers/${id}/reject`, {});
  }
}
