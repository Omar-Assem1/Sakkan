import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { OfferResponse } from '../models/offer.model';
import { OfferService } from './offer.service';

describe('OfferService', () => {
  let service: OfferService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(OfferService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('posts a new offer to /api/offers', () => {
    const response: OfferResponse = {
      id: 1,
      propertyId: 42,
      buyerId: 25,
      amount: 7000000,
      currency: 'EGP',
      message: 'Serious buyer',
      status: 'PENDING',
      expiresAt: '2026-12-07T10:00:00Z',
      createdAt: '2026-11-30T10:00:00Z',
      updatedAt: '2026-11-30T10:00:00Z',
    };

    service
      .submitOffer({ propertyId: 42, amount: 7000000, currency: 'EGP', message: 'Serious buyer' })
      .subscribe((res) => {
        expect(res.id).toBe(1);
        expect(res.status).toBe('PENDING');
      });

    const req = httpMock.expectOne('/api/offers');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      propertyId: 42,
      amount: 7000000,
      currency: 'EGP',
      message: 'Serious buyer',
    });
    req.flush(response);
  });
});
