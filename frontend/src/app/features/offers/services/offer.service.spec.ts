import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { OfferService } from './offer.service';
import { Offer } from '../models/offer.model';

describe('OfferService', () => {
  let service: OfferService;
  let http: HttpTestingController;

  const offer: Offer = {
    id: 12,
    propertyId: 5,
    buyerId: 2,
    amount: 120000,
    currency: 'EGP',
    message: 'Interested',
    status: 'PENDING',
    expiresAt: '2026-12-10T00:00:00Z',
    createdAt: '2026-11-30T00:00:00Z',
    updatedAt: '2026-11-30T00:00:00Z',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [OfferService, provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(OfferService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('loads the authenticated user’s sent and received offers', () => {
    service.getMyOffers().subscribe((offers) => expect(offers).toEqual([offer]));

    const req = http.expectOne('/api/offers/my');
    expect(req.request.method).toBe('GET');
    req.flush([offer]);
  });

  it('submits an offer including its optional expiry', () => {
    const expiry = '2026-12-10T00:00:00Z';

    service.createOffer(5, 120000, 'EGP', 'Interested', expiry).subscribe();

    const req = http.expectOne('/api/offers');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      propertyId: 5,
      amount: 120000,
      currency: 'EGP',
      message: 'Interested',
      expiresAt: expiry,
    });
    req.flush(offer);
  });

  it('routes counter, accept, and reject actions to their endpoints', () => {
    service.counter(12, { amount: 125000, currency: 'EGP', message: 'Counter' }).subscribe();

    const counter = http.expectOne('/api/offers/12/counter');
    expect(counter.request.method).toBe('PATCH');
    counter.flush({ ...offer, amount: 125000, status: 'COUNTERED' });

    service.accept(12).subscribe();
    const accept = http.expectOne('/api/offers/12/accept');
    expect(accept.request.method).toBe('PATCH');
    accept.flush({ ...offer, status: 'ACCEPTED' });

    service.reject(12).subscribe();
    const reject = http.expectOne('/api/offers/12/reject');
    expect(reject.request.method).toBe('PATCH');
    reject.flush({ ...offer, status: 'REJECTED' });
  });
});