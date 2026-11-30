import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { LeadService } from './lead.service';
import { LeadPageResponse, LeadResponse } from '../models/lead.model';

describe('LeadService', () => {
  let service: LeadService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(LeadService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('requests paginated leads without status filter by default', () => {
    const mockPage: LeadPageResponse = {
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    };

    service.getLeads(null, 0, 10).subscribe((res) => {
      expect(res.totalElements).toBe(0);
    });

    const req = httpMock.expectOne('/api/leads?page=0&size=10');
    expect(req.request.method).toBe('GET');
    req.flush(mockPage);
  });

  it('includes status query param when filtering', () => {
    service.getLeads('NEW', 1, 20).subscribe();

    const req = httpMock.expectOne('/api/leads?page=1&size=20&status=NEW');
    expect(req.request.method).toBe('GET');
    req.flush({ content: [], page: 1, size: 20, totalElements: 0, totalPages: 0 });
  });

  it('patches lead status via /api/leads/:id/status', () => {
    const updated: LeadResponse = {
      id: 7,
      propertyId: 12,
      propertyTitle: 'Maadi Villa',
      userId: 33,
      userName: 'salma',
      userEmail: 'salma@example.test',
      userPhone: '+201000000000',
      status: 'CONTACTED',
      createdAt: '2026-11-30T10:00:00Z',
      updatedAt: '2026-11-30T10:05:00Z',
    };

    service.updateLeadStatus(7, 'CONTACTED').subscribe((res) => {
      expect(res.status).toBe('CONTACTED');
    });

    const req = httpMock.expectOne('/api/leads/7/status');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ status: 'CONTACTED' });
    req.flush(updated);
  });

  it('posts a WhatsApp lead via /api/leads/whatsapp', () => {
    const created: LeadResponse = {
      id: 9,
      propertyId: 12,
      propertyTitle: 'Maadi Villa',
      userId: 33,
      userName: 'salma',
      userEmail: 'salma@example.test',
      userPhone: '+201000000000',
      status: 'NEW',
      createdAt: '2026-11-30T10:00:00Z',
      updatedAt: '2026-11-30T10:00:00Z',
    };

    service.recordWhatsAppLead(12).subscribe((res) => {
      expect(res.id).toBe(9);
      expect(res.status).toBe('NEW');
    });

    const req = httpMock.expectOne('/api/leads/whatsapp');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ propertyId: 12 });
    req.flush(created);
  });
});
