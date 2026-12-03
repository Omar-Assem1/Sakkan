import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import {
  CreateMaintenanceTicketRequest,
  MaintenanceStaffOptionResponse,
  MaintenanceTicketHistoryResponse,
  MaintenanceTicketResponse,
  PageResponse,
} from '../models/maintenance.model';
import { MaintenanceService } from './maintenance.service';

describe('MaintenanceService', () => {
  let service: MaintenanceService;
  let httpMock: HttpTestingController;

  const sampleTicket: MaintenanceTicketResponse = {
    id: 101,
    propertyId: 50,
    contractId: 12,
    tenantId: 7,
    assignedStaffId: null,
    category: 'PLUMBING',
    priority: 'HIGH',
    status: 'OPEN',
    title: 'Kitchen sink leak',
    description: 'Water drips continuously under the sink trap.',
    preferredVisitTime: 'Weekdays 18:00-20:00',
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [MaintenanceService, provideHttpClient(), provideHttpClientTesting()],
    });

    service = TestBed.inject(MaintenanceService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should create a ticket via POST /api/maintenance/tickets', () => {
    const payload: CreateMaintenanceTicketRequest = {
      propertyId: 50,
      category: 'PLUMBING',
      priority: 'HIGH',
      title: 'Kitchen sink leak',
      description: 'Water drips continuously under the sink trap.',
      preferredVisitTime: 'Weekdays 18:00-20:00',
    };

    let actual: MaintenanceTicketResponse | undefined;
    service.createTicket(payload).subscribe((ticket) => {
      actual = ticket;
    });

    const req = httpMock.expectOne('/api/maintenance/tickets');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(payload);
    req.flush(sampleTicket, { status: 201, statusText: 'Created' });

    expect(actual).toEqual(sampleTicket);
  });

  it('should list tickets via GET /api/maintenance/tickets appending only defined non-null query params', () => {
    const pageResponse: PageResponse<MaintenanceTicketResponse> = {
      content: [sampleTicket],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    };

    let actual: PageResponse<MaintenanceTicketResponse> | undefined;
    service
      .listTickets({
        propertyId: 50,
        status: 'OPEN',
        priority: null,
        category: undefined,
        sortBy: 'PRIORITY',
        sortDir: 'DESC',
        page: 0,
        size: 20,
      })
      .subscribe((res) => {
        actual = res;
      });

    const req = httpMock.expectOne((request) => request.url === '/api/maintenance/tickets');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys().sort()).toEqual([
      'page',
      'propertyId',
      'size',
      'sortBy',
      'sortDir',
      'status',
    ]);
    expect(req.request.params.get('propertyId')).toBe('50');
    expect(req.request.params.get('status')).toBe('OPEN');
    expect(req.request.params.get('sortBy')).toBe('PRIORITY');
    expect(req.request.params.get('sortDir')).toBe('DESC');
    expect(req.request.params.get('page')).toBe('0');
    expect(req.request.params.get('size')).toBe('20');
    req.flush(pageResponse);

    expect(actual).toEqual(pageResponse);
  });

  it('should list tickets with no query params when called with an empty query', () => {
    const emptyPage: PageResponse<MaintenanceTicketResponse> = {
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    };

    let actual: PageResponse<MaintenanceTicketResponse> | undefined;
    service.listTickets({}).subscribe((res) => {
      actual = res;
    });

    const req = httpMock.expectOne('/api/maintenance/tickets');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys()).toEqual([]);
    req.flush(emptyPage);

    expect(actual).toEqual(emptyPage);
  });

  it('should fetch a single ticket via GET /api/maintenance/tickets/{id}', () => {
    let actual: MaintenanceTicketResponse | undefined;
    service.getTicketById(101).subscribe((ticket) => {
      actual = ticket;
    });

    const req = httpMock.expectOne('/api/maintenance/tickets/101');
    expect(req.request.method).toBe('GET');
    req.flush(sampleTicket);

    expect(actual).toEqual(sampleTicket);
  });

  it('should fetch ticket history via GET /api/maintenance/tickets/{id}/history', () => {
    const history: MaintenanceTicketHistoryResponse[] = [
      {
        id: 2,
        ticketId: 101,
        previousStatus: 'OPEN',
        newStatus: 'ASSIGNED',
        assignedStaffId: 42,
        changedBy: 'user:10',
        occurredAt: '2026-12-01T11:00:00Z',
      },
      {
        id: 1,
        ticketId: 101,
        previousStatus: null,
        newStatus: 'OPEN',
        assignedStaffId: null,
        changedBy: 'user:7',
        occurredAt: '2026-12-01T10:00:00Z',
      },
    ];

    let actual: MaintenanceTicketHistoryResponse[] | undefined;
    service.getTicketHistory(101).subscribe((entries) => {
      actual = entries;
    });

    const req = httpMock.expectOne('/api/maintenance/tickets/101/history');
    expect(req.request.method).toBe('GET');
    req.flush(history);

    expect(actual).toEqual(history);
  });

  it('should assign a ticket via PATCH /api/maintenance/tickets/{id}/assign', () => {
    const assigned: MaintenanceTicketResponse = {
      ...sampleTicket,
      status: 'ASSIGNED',
      assignedStaffId: 42,
    };

    let actual: MaintenanceTicketResponse | undefined;
    service.assignTicket(101, { staffId: 42 }).subscribe((ticket) => {
      actual = ticket;
    });

    const req = httpMock.expectOne('/api/maintenance/tickets/101/assign');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ staffId: 42 });
    req.flush(assigned);

    expect(actual).toEqual(assigned);
  });

  it('should start and resolve a ticket via PATCH endpoints', () => {
    let started: MaintenanceTicketResponse | undefined;
    service.startTicket(101).subscribe((ticket) => {
      started = ticket;
    });

    const startReq = httpMock.expectOne('/api/maintenance/tickets/101/start');
    expect(startReq.request.method).toBe('PATCH');
    expect(startReq.request.body).toEqual({});
    startReq.flush({ ...sampleTicket, status: 'IN_PROGRESS', assignedStaffId: 42 });
    expect(started?.status).toBe('IN_PROGRESS');

    let resolved: MaintenanceTicketResponse | undefined;
    service.resolveTicket(101).subscribe((ticket) => {
      resolved = ticket;
    });

    const resolveReq = httpMock.expectOne('/api/maintenance/tickets/101/resolve');
    expect(resolveReq.request.method).toBe('PATCH');
    expect(resolveReq.request.body).toEqual({});
    resolveReq.flush({ ...sampleTicket, status: 'RESOLVED', assignedStaffId: 42 });
    expect(resolved?.status).toBe('RESOLVED');
  });

  it('should list available maintenance staff via GET /api/maintenance/staff', () => {
    const staff: MaintenanceStaffOptionResponse[] = [
      { id: 40, username: 'alpha_tech' },
      { id: 41, username: 'zayd_tech' },
    ];

    let actual: MaintenanceStaffOptionResponse[] | undefined;
    service.listAvailableStaff().subscribe((options) => {
      actual = options;
    });

    const req = httpMock.expectOne('/api/maintenance/staff');
    expect(req.request.method).toBe('GET');
    req.flush(staff);

    expect(actual).toEqual(staff);
  });
});
