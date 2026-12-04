import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PaymentPageResponse, PaymentResponse } from '../models/payment.model';
import { PaymentService } from './payment.service';

describe('PaymentService', () => {
  let service: PaymentService;
  let httpMock: HttpTestingController;

  const samplePayment: PaymentResponse = {
    id: 7,
    contractId: 42,
    periodStart: '2026-12-01',
    periodEnd: '2026-12-31',
    dueDate: '2026-12-01',
    amount: 15000,
    currency: 'EGP',
    status: 'PENDING',
    paidAt: null,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [PaymentService, provideHttpClient(), provideHttpClientTesting()],
    });

    service = TestBed.inject(PaymentService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should list payments via GET /api/payments appending only defined filters', () => {
    const page: PaymentPageResponse = {
      content: [samplePayment],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    };

    let actual: PaymentPageResponse | undefined;
    service
      .list({
        status: 'OVERDUE',
        contractId: 42,
        from: '2026-12-01',
        to: '2027-01-31',
        page: 0,
        size: 20,
      })
      .subscribe((res) => {
        actual = res;
      });

    const req = httpMock.expectOne((request) => request.url === '/api/payments');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys().sort()).toEqual([
      'contractId',
      'from',
      'page',
      'size',
      'status',
      'to',
    ]);
    expect(req.request.params.get('status')).toBe('OVERDUE');
    expect(req.request.params.get('contractId')).toBe('42');
    expect(req.request.params.get('from')).toBe('2026-12-01');
    expect(req.request.params.get('to')).toBe('2027-01-31');
    expect(req.request.params.get('page')).toBe('0');
    expect(req.request.params.get('size')).toBe('20');
    req.flush(page);

    expect(actual).toEqual(page);
  });

  it('should omit null, undefined, and blank params when listing payments', () => {
    const emptyPage: PaymentPageResponse = {
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    };

    let actual: PaymentPageResponse | undefined;
    service
      .list({ status: null, contractId: undefined, from: '', to: '  ' })
      .subscribe((res) => {
        actual = res;
      });

    const req = httpMock.expectOne('/api/payments');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys()).toEqual([]);
    req.flush(emptyPage);

    expect(actual).toEqual(emptyPage);
  });

  it('should record simulated payment via POST /api/payments/{id}/pay with null body', () => {
    const paid: PaymentResponse = {
      ...samplePayment,
      status: 'PAID',
      paidAt: '2026-12-15T14:30:00Z',
    };

    let actual: PaymentResponse | undefined;
    service.pay(7).subscribe((res) => {
      actual = res;
    });

    const req = httpMock.expectOne('/api/payments/7/pay');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeNull();
    req.flush(paid);

    expect(actual).toEqual(paid);
  });

  it('should propagate RFC 7807 ProblemDetail errors on pay failure (409)', () => {
    let capturedError: HttpErrorResponse | undefined;
    service.pay(7).subscribe({
      error: (err: HttpErrorResponse) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/api/payments/7/pay');
    req.flush(
      { status: 409, title: 'Conflict', detail: 'Invalid status transition from PAID to PAID' },
      { status: 409, statusText: 'Conflict' },
    );

    expect(capturedError?.status).toBe(409);
    expect(capturedError?.error?.detail).toBe('Invalid status transition from PAID to PAID');
  });
});
