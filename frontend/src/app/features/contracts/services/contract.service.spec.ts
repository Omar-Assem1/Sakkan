import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import {
  ContractPageResponse,
  ContractResponse,
  CreateContractRequest,
} from '../models/contract.model';
import { ContractService } from './contract.service';

describe('ContractService', () => {
  let service: ContractService;
  let httpMock: HttpTestingController;

  const sampleContract: ContractResponse = {
    id: 42,
    offerId: 100,
    propertyId: 50,
    ownerId: 10,
    tenantId: 20,
    startDate: '2026-12-01',
    endDate: '2027-12-01',
    monthlyRent: 15000,
    currency: 'EGP',
    status: 'DRAFT',
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    locationName: 'Maadi',
    amenityNames: ['Pool'],
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [ContractService, provideHttpClient(), provideHttpClientTesting()],
    });

    service = TestBed.inject(ContractService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should list contracts via GET /api/contracts appending only defined query params', () => {
    const page: ContractPageResponse = {
      content: [sampleContract],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    };

    let actual: ContractPageResponse | undefined;
    service.list({ status: 'ACTIVE', page: 0, size: 20 }).subscribe((res) => {
      actual = res;
    });

    const req = httpMock.expectOne((request) => request.url === '/api/contracts');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys().sort()).toEqual(['page', 'size', 'status']);
    expect(req.request.params.get('status')).toBe('ACTIVE');
    expect(req.request.params.get('page')).toBe('0');
    expect(req.request.params.get('size')).toBe('20');
    req.flush(page);

    expect(actual).toEqual(page);
  });

  it('should list contracts with no params when called with empty query', () => {
    const emptyPage: ContractPageResponse = {
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    };

    let actual: ContractPageResponse | undefined;
    service.list().subscribe((res) => {
      actual = res;
    });

    const req = httpMock.expectOne('/api/contracts');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys()).toEqual([]);
    req.flush(emptyPage);

    expect(actual).toEqual(emptyPage);
  });

  it('should create a contract via POST /api/contracts with offerId and ISO dates', () => {
    const payload: CreateContractRequest = {
      offerId: 100,
      startDate: '2026-12-01',
      endDate: '2027-12-01',
    };

    let actual: ContractResponse | undefined;
    service.create(payload).subscribe((res) => {
      actual = res;
    });

    const req = httpMock.expectOne('/api/contracts');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(payload);
    req.flush(sampleContract, { status: 201, statusText: 'Created' });

    expect(actual).toEqual(sampleContract);
  });

  it('should activate a contract via POST /api/contracts/{id}/activate with null body', () => {
    const activeContract: ContractResponse = { ...sampleContract, status: 'ACTIVE' };

    let actual: ContractResponse | undefined;
    service.activate(42).subscribe((res) => {
      actual = res;
    });

    const req = httpMock.expectOne('/api/contracts/42/activate');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeNull();
    req.flush(activeContract);

    expect(actual).toEqual(activeContract);
  });

  it('should propagate RFC 7807 ProblemDetail errors on activate conflict (409)', () => {
    let capturedError: HttpErrorResponse | undefined;
    service.activate(42).subscribe({
      error: (err: HttpErrorResponse) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/api/contracts/42/activate');
    req.flush(
      { status: 409, title: 'Conflict', detail: 'Contract is already ACTIVE' },
      { status: 409, statusText: 'Conflict' },
    );

    expect(capturedError?.status).toBe(409);
    expect(capturedError?.error?.detail).toBe('Contract is already ACTIVE');
  });
});
