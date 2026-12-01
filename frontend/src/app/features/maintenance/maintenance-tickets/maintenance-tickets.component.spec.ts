import { registerLocaleData } from '@angular/common';
import localeAr from '@angular/common/locales/ar';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { Subject, of, throwError } from 'rxjs';
import { LanguageService } from '../../../core/services/language.service';
import { TokenStorageService, UserRole } from '../../../core/services/token-storage.service';

registerLocaleData(localeAr);
import {
  MaintenanceStaffOptionResponse,
  MaintenanceTicketHistoryResponse,
  MaintenanceTicketResponse,
  PageResponse,
  TicketStatus,
} from '../models/maintenance.model';
import { MaintenanceService } from '../services/maintenance.service';
import { MaintenanceTicketsComponent } from './maintenance-tickets.component';

const TEST_TRANSLATIONS = {
  en: {
    MAINTENANCE: {
      CATEGORIES: {
        PLUMBING: 'Plumbing',
        ELECTRICAL: 'Electrical',
        HVAC: 'HVAC',
        APPLIANCE: 'Appliance',
        STRUCTURAL: 'Structural',
        PEST_CONTROL: 'Pest Control',
        GENERAL: 'General',
      },
      PRIORITIES: {
        LOW: 'Low',
        MEDIUM: 'Medium',
        HIGH: 'High',
        URGENT: 'Urgent',
      },
      STATUSES: {
        OPEN: 'Open',
        ASSIGNED: 'Assigned',
        IN_PROGRESS: 'In Progress',
        RESOLVED: 'Resolved',
      },
      SORT: {
        CREATED_AT: 'Created Date',
        PRIORITY: 'Priority Severity',
        ASC: 'Ascending',
        DESC: 'Descending',
      },
      PROPERTY_ENTRY: {
        REPORT_ISSUE: 'Report Maintenance Issue',
      },
      LIST: {
        TITLE: 'Maintenance Tickets',
        SUBTITLE_TENANT: 'Track your maintenance requests.',
        SUBTITLE_MANAGER: 'Review and assign maintenance tickets.',
        SUBTITLE_STAFF: 'Work through assigned tickets.',
        SUBTITLE_ADMIN: 'Oversee all maintenance tickets.',
        PROPERTY_SCOPED_BADGE: 'Property #{{ id }}',
        NEW_TICKET: 'New Maintenance Ticket',
        LOADING: 'Loading maintenance tickets...',
        NO_STAFF_AVAILABLE: 'No enabled maintenance staff available for assignment.',
        NO_ALTERNATE_STAFF: 'No other enabled maintenance staff available for reassignment.',
        STAFF_LOAD_FAILED: 'Could not load assignable maintenance staff list.',
        PREFERRED_VISIT_TIME: 'Preferred visit:',
        EMPTY_TITLE: 'No maintenance tickets found',
        EMPTY_DESCRIPTION: 'No tickets match your current filters.',
        FILTERS: {
          PROPERTY_ID: 'Property ID',
          PROPERTY_ID_PLACEHOLDER: 'e.g. 50',
          INVALID_PROPERTY_ID: 'Enter a positive whole number.',
          STATUS: 'Status',
          STATUS_ALL: 'All Statuses',
          PRIORITY: 'Priority',
          PRIORITY_ALL: 'All Priorities',
          CATEGORY: 'Category',
          CATEGORY_ALL: 'All Categories',
          SORT_BY: 'Sort By',
          SORT_DIR: 'Direction',
          RESET: 'Reset Filters',
        },
        COLUMNS: {
          ID: 'Ticket',
          PROPERTY: 'Property',
          CATEGORY: 'Category',
          PRIORITY: 'Priority',
          STATUS: 'Status',
          ASSIGNEE: 'Assigned Staff',
          CREATED_AT: 'Created',
          ACTIONS: 'Actions',
          UNASSIGNED: 'Unassigned',
        },
        ACTIONS: {
          ASSIGN: 'Assign',
          REASSIGN: 'Reassign',
          SELECT_STAFF: 'Select staff...',
          CONFIRM_ASSIGN: 'Assign',
          CONFIRM_REASSIGN: 'Reassign',
          START: 'Start Work',
          RESOLVE: 'Mark Resolved',
          VIEW_HISTORY: 'View History',
          DISMISS: 'Dismiss',
        },
        PAGINATION: {
          PREVIOUS: 'Previous',
          NEXT: 'Next',
          SUMMARY: 'Page {{ page }} of {{ totalPages }} ({{ total }} tickets)',
        },
        TOASTS: {
          ASSIGNED: 'Ticket #{{ id }} assigned successfully.',
          REASSIGNED: 'Ticket #{{ id }} reassigned successfully.',
          STARTED: 'Ticket #{{ id }} is now in progress.',
          RESOLVED: 'Ticket #{{ id }} has been marked as resolved.',
        },
      },
      HISTORY: {
        TITLE: 'Status History',
        SUBTITLE: 'Ticket #{{ id }} audit timeline',
        LOADING: 'Loading ticket history...',
        EMPTY: 'No status history entries recorded yet.',
        CREATED: 'Created',
        REASSIGNED: 'Reassigned',
        ASSIGNED_STAFF_LABEL: 'Assigned staff',
        CHANGED_BY_LABEL: 'Changed by',
        RETRY: 'Retry',
        CLOSE: 'Close history panel',
        ARROW: '→',
        ERRORS: {
          FORBIDDEN_403: 'You do not have permission to view this ticket history.',
          NOT_FOUND_404: 'This maintenance ticket was not found.',
          GENERIC: 'Could not load ticket history.',
        },
      },
      ERRORS: {
        VALIDATION_400: 'Please check the submitted details.',
        UNAUTHORIZED_401: 'Please sign in.',
        FORBIDDEN_403: 'You do not have permission to perform this action.',
        NOT_FOUND_404: 'Ticket or staff member was not found.',
        CONFLICT_409: 'This ticket status cannot be changed as requested.',
        LOAD_FAILED: 'Could not load maintenance tickets.',
        ACTION_FAILED: 'Could not update the maintenance ticket.',
        GENERIC: 'Something went wrong.',
      },
    },
  },
};

function makeTicket(id: number, status: TicketStatus, assignedStaffId: number | null = null): MaintenanceTicketResponse {
  return {
    id,
    propertyId: 50,
    contractId: 12,
    tenantId: 7,
    assignedStaffId,
    category: 'PLUMBING',
    priority: 'HIGH',
    status,
    title: `Ticket ${id} title`,
    description: `Description for ticket ${id}`,
    preferredVisitTime: null,
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
  };
}

const ALL_STATUS_TICKETS: MaintenanceTicketResponse[] = [
  makeTicket(1, 'OPEN', null),
  makeTicket(2, 'ASSIGNED', 40),
  makeTicket(3, 'IN_PROGRESS', 40),
  makeTicket(4, 'RESOLVED', 40),
];

const STAFF_OPTIONS: MaintenanceStaffOptionResponse[] = [
  { id: 40, username: 'alpha_tech' },
  { id: 41, username: 'zayd_tech' },
];

describe('MaintenanceTicketsComponent — Listing 16', () => {
  let maintenanceServiceSpy: {
    listTickets: ReturnType<typeof vi.fn>;
    listAvailableStaff: ReturnType<typeof vi.fn>;
    assignTicket: ReturnType<typeof vi.fn>;
    startTicket: ReturnType<typeof vi.fn>;
    resolveTicket: ReturnType<typeof vi.fn>;
    getTicketHistory: ReturnType<typeof vi.fn>;
  };

  async function setup(options: {
    role: UserRole;
    tickets?: MaintenanceTicketResponse[];
    totalElements?: number;
    totalPages?: number;
    page?: number;
    staff?: MaintenanceStaffOptionResponse[];
    queryPropertyId?: string | null;
    propertyIdInput?: number | null;
    embedded?: boolean;
  }): Promise<{ fixture: ComponentFixture<MaintenanceTicketsComponent>; component: MaintenanceTicketsComponent }> {
    localStorage.clear();
    const tickets = options.tickets ?? ALL_STATUS_TICKETS;
    const pageData: PageResponse<MaintenanceTicketResponse> = {
      content: tickets,
      page: options.page ?? 0,
      size: 10,
      totalElements: options.totalElements ?? tickets.length,
      totalPages: options.totalPages ?? (tickets.length > 0 ? 1 : 0),
    };

    maintenanceServiceSpy = {
      listTickets: vi.fn().mockReturnValue(of(pageData)),
      listAvailableStaff: vi.fn().mockReturnValue(of(options.staff ?? STAFF_OPTIONS)),
      assignTicket: vi.fn().mockImplementation((id: number, body: { staffId: number }) =>
        of(makeTicket(id, 'ASSIGNED', body.staffId)),
      ),
      startTicket: vi.fn().mockImplementation((id: number) => of(makeTicket(id, 'IN_PROGRESS', 40))),
      resolveTicket: vi.fn().mockImplementation((id: number) => of(makeTicket(id, 'RESOLVED', 40))),
      getTicketHistory: vi.fn().mockImplementation((ticketId: number) =>
        of([
          {
            id: ticketId * 10 + 1,
            ticketId,
            previousStatus: null,
            newStatus: 'OPEN',
            assignedStaffId: null,
            changedBy: 'user:7',
            occurredAt: '2026-12-01T10:00:00Z',
          } satisfies MaintenanceTicketHistoryResponse,
        ]),
      ),
    };

    const queryParams: Record<string, string> = {};
    if (options.queryPropertyId != null) {
      queryParams['propertyId'] = options.queryPropertyId;
    }

    await TestBed.configureTestingModule({
      imports: [
        MaintenanceTicketsComponent,
        TranslocoTestingModule.forRoot({
          langs: { ...TEST_TRANSLATIONS, ar: TEST_TRANSLATIONS.en },
          translocoConfig: { availableLangs: ['en', 'ar'], defaultLang: 'en' },
        }),
      ],
      providers: [
        provideRouter([]),
        TokenStorageService,
        { provide: MaintenanceService, useValue: maintenanceServiceSpy },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: convertToParamMap({}),
              queryParamMap: convertToParamMap(queryParams),
            },
          },
        },
      ],
    }).compileComponents();

    const tokenStorage = TestBed.inject(TokenStorageService);
    tokenStorage.saveToken('test-jwt');
    tokenStorage.saveRole(options.role);

    const fixture = TestBed.createComponent(MaintenanceTicketsComponent);
    if (options.propertyIdInput !== undefined) {
      fixture.componentRef.setInput('propertyIdInput', options.propertyIdInput);
    }
    if (options.embedded !== undefined) {
      fixture.componentRef.setInput('embedded', options.embedded);
    }
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance };
  }

  afterEach(() => {
    localStorage.clear();
  });

  function setSelect(fixture: ComponentFixture<MaintenanceTicketsComponent>, selector: string, value: string): void {
    const el = fixture.nativeElement.querySelector(selector) as HTMLSelectElement;
    expect(el, `select ${selector}`).toBeTruthy();
    el.value = value;
    el.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  it('enforces role-based action matrix for BUYER_TENANT across all 4 statuses', async () => {
    const { fixture } = await setup({ role: 'BUYER_TENANT' });

    expect(maintenanceServiceSpy.listAvailableStaff).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="new-ticket-link"]')).toBeTruthy();

    for (const id of [1, 2, 3, 4]) {
      expect(fixture.nativeElement.querySelector(`[data-testid="assign-select-${id}"]`)).toBeNull();
      expect(fixture.nativeElement.querySelector(`[data-testid="assign-btn-${id}"]`)).toBeNull();
      expect(fixture.nativeElement.querySelector(`[data-testid="start-btn-${id}"]`)).toBeNull();
      expect(fixture.nativeElement.querySelector(`[data-testid="resolve-btn-${id}"]`)).toBeNull();
    }
  });

  it('enforces role-based action matrix for OWNER, AGENT, and ADMIN (assign OPEN, reassign ASSIGNED excluding current staff, none on IN_PROGRESS/RESOLVED)', async () => {
    for (const role of ['OWNER', 'AGENT', 'ADMIN'] as const) {
      const { fixture } = await setup({ role });

      expect(maintenanceServiceSpy.listAvailableStaff).toHaveBeenCalledTimes(1);
      expect(fixture.nativeElement.querySelector('[data-testid="new-ticket-link"]')).toBeNull();

      // OPEN ticket (id=1): both staff options selectable
      const openSelect = fixture.nativeElement.querySelector('[data-testid="assign-select-1"]') as HTMLSelectElement;
      expect(openSelect, role).toBeTruthy();
      expect(Array.from(openSelect.options).map((o) => o.value)).toEqual(['', '40', '41']);
      expect(fixture.nativeElement.querySelector('[data-testid="assign-btn-1"]')).toBeTruthy();

      // ASSIGNED ticket (id=2, assignedStaffId=40): excludes staff 40 to prevent same-staff 409
      const assignedSelect = fixture.nativeElement.querySelector('[data-testid="assign-select-2"]') as HTMLSelectElement;
      expect(assignedSelect, role).toBeTruthy();
      expect(Array.from(assignedSelect.options).map((o) => o.value)).toEqual(['', '41']);
      expect(fixture.nativeElement.querySelector('[data-testid="assign-btn-2"]')).toBeTruthy();

      // IN_PROGRESS (3) and RESOLVED (4): no assign controls
      expect(fixture.nativeElement.querySelector('[data-testid="assign-select-3"]')).toBeNull();
      expect(fixture.nativeElement.querySelector('[data-testid="assign-select-4"]')).toBeNull();

      // Never show staff start/resolve buttons
      for (const id of [1, 2, 3, 4]) {
        expect(fixture.nativeElement.querySelector(`[data-testid="start-btn-${id}"]`)).toBeNull();
        expect(fixture.nativeElement.querySelector(`[data-testid="resolve-btn-${id}"]`)).toBeNull();
      }

      // Displays resolved username rather than raw ID
      expect(fixture.nativeElement.querySelector('[data-testid="ticket-assignee-2"]')?.textContent).toContain('alpha_tech');

      TestBed.resetTestingModule();
    }
  });

  it('enforces role-based action matrix for MAINTENANCE_STAFF (start ASSIGNED, resolve IN_PROGRESS only)', async () => {
    const { fixture } = await setup({ role: 'MAINTENANCE_STAFF' });

    expect(maintenanceServiceSpy.listAvailableStaff).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="start-btn-1"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="start-btn-2"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="start-btn-3"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="start-btn-4"]')).toBeNull();

    expect(fixture.nativeElement.querySelector('[data-testid="resolve-btn-1"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="resolve-btn-2"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="resolve-btn-3"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="resolve-btn-4"]')).toBeNull();

    for (const id of [1, 2, 3, 4]) {
      expect(fixture.nativeElement.querySelector(`[data-testid="assign-select-${id}"]`)).toBeNull();
    }
    expect(fixture.nativeElement.querySelector('[data-testid="ticket-assignee-2"]')?.textContent).toContain('#40');
  });

  it('sends exact filter, severity sort, and pagination params and resets page to 0 when filters change', async () => {
    const { fixture } = await setup({ role: 'ADMIN', totalElements: 25, totalPages: 3, page: 0 });

    expect(maintenanceServiceSpy.listTickets).toHaveBeenLastCalledWith({
      sortBy: 'CREATED_AT',
      sortDir: 'DESC',
      page: 0,
      size: 10,
    });

    // Advance to page 1
    const nextBtn = fixture.nativeElement.querySelector('[data-testid="pagination-next"]') as HTMLButtonElement;
    expect(nextBtn).toBeTruthy();
    nextBtn.click();
    fixture.detectChanges();
    expect(maintenanceServiceSpy.listTickets).toHaveBeenLastCalledWith({
      sortBy: 'CREATED_AT',
      sortDir: 'DESC',
      page: 1,
      size: 10,
    });

    // Apply filters + PRIORITY ASC sort -> resets page back to 0
    setSelect(fixture, '[data-testid="filter-status"]', 'OPEN');
    setSelect(fixture, '[data-testid="filter-priority"]', 'URGENT');
    setSelect(fixture, '[data-testid="filter-category"]', 'HVAC');
    setSelect(fixture, '[data-testid="sort-by"]', 'PRIORITY');
    setSelect(fixture, '[data-testid="sort-dir"]', 'ASC');

    const propInput = fixture.nativeElement.querySelector('[data-testid="filter-property-id"]') as HTMLInputElement;
    propInput.value = '77';
    propInput.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(maintenanceServiceSpy.listTickets).toHaveBeenLastCalledWith({
      propertyId: 77,
      status: 'OPEN',
      priority: 'URGENT',
      category: 'HVAC',
      sortBy: 'PRIORITY',
      sortDir: 'ASC',
      page: 0,
      size: 10,
    });
  });

  it('locks propertyId in embedded modal mode, hides manual propertyId input, and emits requestNewTicket for tenant', async () => {
    const { fixture, component } = await setup({
      role: 'BUYER_TENANT',
      propertyIdInput: 88,
      embedded: true,
    });
    const newTicketSpy = vi.fn();
    component.requestNewTicket.subscribe(newTicketSpy);

    expect(fixture.nativeElement.querySelector('[data-testid="filter-property-id"]')).toBeNull();
    expect(maintenanceServiceSpy.listTickets).toHaveBeenCalledWith({
      propertyId: 88,
      sortBy: 'CREATED_AT',
      sortDir: 'DESC',
      page: 0,
      size: 10,
    });

    const newTicketBtn = fixture.nativeElement.querySelector('[data-testid="embedded-new-ticket-btn"] button') as HTMLButtonElement;
    expect(newTicketBtn).toBeTruthy();
    newTicketBtn.click();
    fixture.detectChanges();
    expect(newTicketSpy).toHaveBeenCalledTimes(1);
  });

  it('assigns OPEN ticket and reassigns ASSIGNED ticket via staff dropdown and shows success feedback', async () => {
    const { fixture } = await setup({ role: 'OWNER' });

    setSelect(fixture, '[data-testid="assign-select-1"]', '40');
    const assignBtn = fixture.nativeElement.querySelector('[data-testid="assign-btn-1"] button') as HTMLButtonElement;
    assignBtn.click();
    fixture.detectChanges();

    expect(maintenanceServiceSpy.assignTicket).toHaveBeenCalledWith(1, { staffId: 40 });
    expect(fixture.nativeElement.querySelector('[data-testid="tickets-toast"]')?.textContent).toContain('#1');

    setSelect(fixture, '[data-testid="assign-select-2"]', '41');
    const reassignBtn = fixture.nativeElement.querySelector('[data-testid="assign-btn-2"] button') as HTMLButtonElement;
    reassignBtn.click();
    fixture.detectChanges();

    expect(maintenanceServiceSpy.assignTicket).toHaveBeenCalledWith(2, { staffId: 41 });
    expect(fixture.nativeElement.querySelector('[data-testid="tickets-toast"]')?.textContent).toContain('#2');
  });

  it('triggers startTicket and resolveTicket for MAINTENANCE_STAFF and shows success feedback', async () => {
    const { fixture } = await setup({ role: 'MAINTENANCE_STAFF' });

    const startBtn = fixture.nativeElement.querySelector('[data-testid="start-btn-2"] button') as HTMLButtonElement;
    startBtn.click();
    fixture.detectChanges();

    expect(maintenanceServiceSpy.startTicket).toHaveBeenCalledWith(2);
    expect(fixture.nativeElement.querySelector('[data-testid="tickets-toast"]')?.textContent).toContain('#2');

    const resolveBtn = fixture.nativeElement.querySelector('[data-testid="resolve-btn-3"] button') as HTMLButtonElement;
    resolveBtn.click();
    fixture.detectChanges();

    expect(maintenanceServiceSpy.resolveTicket).toHaveBeenCalledWith(3);
    expect(fixture.nativeElement.querySelector('[data-testid="tickets-toast"]')?.textContent).toContain('#3');
  });

  it('shows translated error alerts for 403/404 and reloads ticket list automatically on 409 conflict', async () => {
    const { fixture } = await setup({ role: 'MAINTENANCE_STAFF' });
    const initialLoadCalls = maintenanceServiceSpy.listTickets.mock.calls.length;

    maintenanceServiceSpy.startTicket.mockReturnValueOnce(
      throwError(() => new HttpErrorResponse({ status: 409, error: { detail: 'Already started' } })),
    );
    (fixture.nativeElement.querySelector('[data-testid="start-btn-2"] button') as HTMLButtonElement).click();
    fixture.detectChanges();

    const errorEl = fixture.nativeElement.querySelector('[data-testid="tickets-error"]');
    expect(errorEl).toBeTruthy();
    expect(errorEl.textContent).toContain('Already started');
    expect(maintenanceServiceSpy.listTickets.mock.calls.length).toBe(initialLoadCalls + 1);

    maintenanceServiceSpy.listTickets.mockReturnValueOnce(
      throwError(() => new HttpErrorResponse({ status: 403, error: { detail: 'Property out of scope' } })),
    );
    setSelect(fixture, '[data-testid="filter-status"]', 'OPEN');
    expect(fixture.nativeElement.querySelector('[data-testid="tickets-error"]')?.textContent).toContain(
      'Property out of scope',
    );
  });

  it('renders empty state when no tickets match and shows no-staff hint when manager has zero available staff', async () => {
    const { fixture } = await setup({ role: 'OWNER', tickets: [], staff: [] });

    expect(fixture.nativeElement.querySelector('[data-testid="tickets-empty"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="no-staff-hint"]')).toBeTruthy();
  });

  it('renders View History button for every role across all statuses and opens/closes the history panel without disturbing the list', async () => {
    const roles: UserRole[] = ['BUYER_TENANT', 'OWNER', 'AGENT', 'MAINTENANCE_STAFF', 'ADMIN'];

    for (const role of roles) {
      TestBed.resetTestingModule();
      const { fixture } = await setup({ role });

      for (const id of [1, 2, 3, 4]) {
        expect(
          fixture.nativeElement.querySelector(`[data-testid="history-btn-${id}"] button`),
          `${role} ticket ${id}`,
        ).toBeTruthy();
      }

      const historyBtn = fixture.nativeElement.querySelector(
        '[data-testid="history-btn-2"] button',
      ) as HTMLButtonElement;
      historyBtn.click();
      fixture.detectChanges();

      expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledWith(2);
      const panelDialog = fixture.nativeElement.querySelector('[data-testid="history-panel-dialog"]');
      expect(panelDialog, `${role} history dialog`).toBeTruthy();
      expect(panelDialog.textContent).toContain('Ticket #2 audit timeline');

      const closeBtn = fixture.nativeElement.querySelector(
        '[data-testid="history-close-btn"]',
      ) as HTMLButtonElement;
      closeBtn.click();
      fixture.detectChanges();

      expect(fixture.nativeElement.querySelector('[data-testid="history-panel-dialog"]')).toBeNull();
      expect(fixture.nativeElement.querySelectorAll('[data-testid^="ticket-row-"]').length).toBe(4);
    }
  });

  it('refreshes an open history panel automatically after assign, start, and resolve mutations', async () => {
    // Assign mutation while ticket #1 history panel is open
    const ownerSetup = await setup({ role: 'OWNER' });
    (
      ownerSetup.fixture.nativeElement.querySelector(
        '[data-testid="history-btn-1"] button',
      ) as HTMLButtonElement
    ).click();
    ownerSetup.fixture.detectChanges();
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(1);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(1);

    setSelect(ownerSetup.fixture, '[data-testid="assign-select-1"]', '40');
    (
      ownerSetup.fixture.nativeElement.querySelector(
        '[data-testid="assign-btn-1"] button',
      ) as HTMLButtonElement
    ).click();
    ownerSetup.fixture.detectChanges();

    expect(maintenanceServiceSpy.assignTicket).toHaveBeenCalledWith(1, { staffId: 40 });
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(2);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(1);

    // Start mutation while ticket #2 history panel is open
    TestBed.resetTestingModule();
    const staffStartSetup = await setup({ role: 'MAINTENANCE_STAFF' });
    (
      staffStartSetup.fixture.nativeElement.querySelector(
        '[data-testid="history-btn-2"] button',
      ) as HTMLButtonElement
    ).click();
    staffStartSetup.fixture.detectChanges();
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(1);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(2);

    (
      staffStartSetup.fixture.nativeElement.querySelector(
        '[data-testid="start-btn-2"] button',
      ) as HTMLButtonElement
    ).click();
    staffStartSetup.fixture.detectChanges();

    expect(maintenanceServiceSpy.startTicket).toHaveBeenCalledWith(2);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(2);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(2);

    // Resolve mutation while ticket #3 history panel is open
    TestBed.resetTestingModule();
    const staffResolveSetup = await setup({ role: 'MAINTENANCE_STAFF' });
    (
      staffResolveSetup.fixture.nativeElement.querySelector(
        '[data-testid="history-btn-3"] button',
      ) as HTMLButtonElement
    ).click();
    staffResolveSetup.fixture.detectChanges();
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(1);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(3);

    (
      staffResolveSetup.fixture.nativeElement.querySelector(
        '[data-testid="resolve-btn-3"] button',
      ) as HTMLButtonElement
    ).click();
    staffResolveSetup.fixture.detectChanges();

    expect(maintenanceServiceSpy.resolveTicket).toHaveBeenCalledWith(3);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(2);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(3);
  });

  it('rejects non-positive or decimal propertyId filter inputs (0, -5, 1.5) without firing HTTP requests and clears on valid input', async () => {
    const { fixture } = await setup({ role: 'ADMIN' });
    const initialCalls = maintenanceServiceSpy.listTickets.mock.calls.length;
    const input = fixture.nativeElement.querySelector('[data-testid="filter-property-id"]') as HTMLInputElement;

    for (const bad of ['0', '-5', '1.5']) {
      input.value = bad;
      input.dispatchEvent(new Event('change'));
      fixture.detectChanges();

      const errorEl = fixture.nativeElement.querySelector('[data-testid="filter-property-id-error"]');
      expect(errorEl, `bad value ${bad}`).toBeTruthy();
      expect(errorEl.textContent).toContain('Enter a positive whole number.');
      expect(maintenanceServiceSpy.listTickets).toHaveBeenCalledTimes(initialCalls);
    }

    input.value = '50';
    input.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="filter-property-id-error"]')).toBeNull();
    expect(maintenanceServiceSpy.listTickets).toHaveBeenCalledTimes(initialCalls + 1);
    expect(maintenanceServiceSpy.listTickets).toHaveBeenLastCalledWith(
      expect.objectContaining({ propertyId: 50, page: 0 }),
    );
  });

  it('resets filters, banners, and open history drawer when embedded propertyIdInput changes in-place', async () => {
    const { fixture } = await setup({ role: 'OWNER', propertyIdInput: 50, embedded: true });

    setSelect(fixture, '[data-testid="filter-status"]', 'OPEN');
    setSelect(fixture, '[data-testid="sort-by"]', 'PRIORITY');
    setSelect(fixture, '[data-testid="assign-select-1"]', '40');
    (fixture.nativeElement.querySelector('[data-testid="assign-btn-1"] button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="tickets-toast"]')).toBeTruthy();

    (fixture.nativeElement.querySelector('[data-testid="history-btn-1"] button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="history-panel-dialog"]')).toBeTruthy();

    fixture.componentRef.setInput('propertyIdInput', 60);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="history-panel-dialog"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="tickets-toast"]')).toBeNull();
    expect((fixture.nativeElement.querySelector('[data-testid="filter-status"]') as HTMLSelectElement).value).toBe('');
    expect((fixture.nativeElement.querySelector('[data-testid="sort-by"]') as HTMLSelectElement).value).toBe(
      'CREATED_AT',
    );
    expect(maintenanceServiceSpy.listTickets).toHaveBeenLastCalledWith({
      propertyId: 60,
      sortBy: 'CREATED_AT',
      sortDir: 'DESC',
      page: 0,
      size: 10,
    });
  });

  it('cancels the previous in-flight listTickets request when a newer filter change fires', async () => {
    const { fixture } = await setup({ role: 'ADMIN' });
    const first$ = new Subject<PageResponse<MaintenanceTicketResponse>>();
    const second$ = new Subject<PageResponse<MaintenanceTicketResponse>>();

    maintenanceServiceSpy.listTickets.mockReturnValueOnce(first$).mockReturnValueOnce(second$);

    setSelect(fixture, '[data-testid="filter-status"]', 'OPEN');
    setSelect(fixture, '[data-testid="filter-status"]', 'RESOLVED');

    expect(first$.observed).toBe(false);
    expect(second$.observed).toBe(true);

    const newerTicket = makeTicket(99, 'RESOLVED', 40);
    second$.next({ content: [newerTicket], page: 0, size: 10, totalElements: 1, totalPages: 1 });
    second$.complete();
    first$.next({ content: [makeTicket(1, 'OPEN', null)], page: 0, size: 10, totalElements: 1, totalPages: 1 });
    first$.complete();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="ticket-row-99"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="ticket-row-1"]')).toBeNull();
  });

  it('renders DatePipe cleanly in Arabic locale mode without throwing NG0701', async () => {
    const { fixture } = await setup({ role: 'BUYER_TENANT' });
    const languageService = TestBed.inject(LanguageService);

    expect(() => {
      languageService.setLanguage('ar');
      fixture.detectChanges();
    }).not.toThrow();

    expect(fixture.nativeElement.querySelector('[data-testid="ticket-row-1"]')).toBeTruthy();
  });

  it('uses strictly logical Tailwind directional classes for RTL compatibility', async () => {
    const { fixture } = await setup({ role: 'OWNER' });
    const allElements = fixture.nativeElement.querySelectorAll('*');
    allElements.forEach((el: Element) => {
      const cls = typeof el.className === 'string' ? el.className : el.getAttribute('class') || '';
      expect(cls).not.toMatch(
        /\b(ml-|mr-|pl-|pr-|text-left|text-right|left-|right-|border-l|border-r)/,
      );
    });
  });
});
