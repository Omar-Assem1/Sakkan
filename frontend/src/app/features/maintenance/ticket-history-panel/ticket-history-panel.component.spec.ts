import { registerLocaleData } from '@angular/common';
import localeAr from '@angular/common/locales/ar';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { of, throwError } from 'rxjs';
import { LanguageService } from '../../../core/services/language.service';
import {
  MaintenanceTicketHistoryResponse,
  MaintenanceTicketResponse,
} from '../models/maintenance.model';
import { MaintenanceService } from '../services/maintenance.service';
import { TicketHistoryPanelComponent } from './ticket-history-panel.component';

registerLocaleData(localeAr);

const TEST_TRANSLATIONS = {
  en: {
    MAINTENANCE: {
      STATUSES: {
        OPEN: 'Open',
        ASSIGNED: 'Assigned',
        IN_PROGRESS: 'In Progress',
        RESOLVED: 'Resolved',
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
    },
  },
};

const SAMPLE_TICKET: MaintenanceTicketResponse = {
  id: 101,
  propertyId: 50,
  contractId: 12,
  tenantId: 7,
  assignedStaffId: 41,
  category: 'PLUMBING',
  priority: 'HIGH',
  status: 'RESOLVED',
  title: 'Kitchen drain leak',
  description: 'Pipe beneath sink drips.',
  preferredVisitTime: null,
  createdAt: '2026-12-01T08:00:00Z',
  updatedAt: '2026-12-01T12:00:00Z',
};

const FULL_LIFECYCLE_HISTORY: MaintenanceTicketHistoryResponse[] = [
  {
    id: 5,
    ticketId: 101,
    previousStatus: 'IN_PROGRESS',
    newStatus: 'RESOLVED',
    assignedStaffId: 41,
    changedBy: 'user:41',
    occurredAt: '2026-12-01T12:00:00Z',
  },
  {
    id: 4,
    ticketId: 101,
    previousStatus: 'ASSIGNED',
    newStatus: 'IN_PROGRESS',
    assignedStaffId: 41,
    changedBy: 'user:41',
    occurredAt: '2026-12-01T11:00:00Z',
  },
  {
    id: 3,
    ticketId: 101,
    previousStatus: 'ASSIGNED',
    newStatus: 'ASSIGNED',
    assignedStaffId: 41,
    changedBy: 'user:20',
    occurredAt: '2026-12-01T10:00:00Z',
  },
  {
    id: 2,
    ticketId: 101,
    previousStatus: 'OPEN',
    newStatus: 'ASSIGNED',
    assignedStaffId: 40,
    changedBy: 'user:10',
    occurredAt: '2026-12-01T09:00:00Z',
  },
  {
    id: 1,
    ticketId: 101,
    previousStatus: null,
    newStatus: 'OPEN',
    assignedStaffId: null,
    changedBy: 'user:7',
    occurredAt: '2026-12-01T08:00:00Z',
  },
];

describe('TicketHistoryPanelComponent', () => {
  let maintenanceServiceSpy: { getTicketHistory: ReturnType<typeof vi.fn> };

  async function setup(options?: {
    ticket?: MaintenanceTicketResponse;
    history?: MaintenanceTicketHistoryResponse[];
    staffNameById?: Record<number, string>;
    refreshVersion?: number;
  }): Promise<{
    fixture: ComponentFixture<TicketHistoryPanelComponent>;
    component: TicketHistoryPanelComponent;
  }> {
    maintenanceServiceSpy = {
      getTicketHistory: vi.fn().mockReturnValue(of(options?.history ?? FULL_LIFECYCLE_HISTORY)),
    };

    await TestBed.configureTestingModule({
      imports: [
        TicketHistoryPanelComponent,
        TranslocoTestingModule.forRoot({
          langs: { ...TEST_TRANSLATIONS, ar: TEST_TRANSLATIONS.en },
          translocoConfig: { availableLangs: ['en', 'ar'], defaultLang: 'en' },
        }),
      ],
      providers: [{ provide: MaintenanceService, useValue: maintenanceServiceSpy }],
    }).compileComponents();

    const fixture = TestBed.createComponent(TicketHistoryPanelComponent);
    fixture.componentRef.setInput('ticket', options?.ticket ?? SAMPLE_TICKET);
    if (options?.staffNameById !== undefined) {
      fixture.componentRef.setInput('staffNameById', options.staffNameById);
    }
    if (options?.refreshVersion !== undefined) {
      fixture.componentRef.setInput('refreshVersion', options.refreshVersion);
    }
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance };
  }

  it('loads history on init and renders entries newest-first with creation, reassignment, staff username, and fallback #id', async () => {
    const { fixture } = await setup({ staffNameById: { 41: 'zayd_tech' } });

    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledWith(101);

    const items = Array.from(
      fixture.nativeElement.querySelectorAll('[data-testid^="history-entry-"]'),
    ) as HTMLElement[];
    expect(items.map((el) => el.getAttribute('data-testid'))).toEqual([
      'history-entry-5',
      'history-entry-4',
      'history-entry-3',
      'history-entry-2',
      'history-entry-1',
    ]);

    // Creation entry (id=1, previousStatus=null)
    expect(items[4].textContent).toContain('Created');
    expect(items[4].textContent).toContain('Open');
    expect(items[4].textContent).toContain('user:7');

    // Assignment entry (id=2, assignedStaffId=40 not in staffNameById -> falls back to #40)
    expect(items[3].textContent).toContain('Open');
    expect(items[3].textContent).toContain('Assigned');
    expect(items[3].textContent).toContain('#40');

    // Reassignment entry (id=3, ASSIGNED -> ASSIGNED, assignedStaffId=41 resolved to zayd_tech)
    expect(items[2].textContent).toContain('Reassigned');
    expect(items[2].textContent).toContain('zayd_tech');
    expect(items[2].textContent).toContain('user:20');

    // Start (id=4) and Resolve (id=5)
    expect(items[1].textContent).toContain('In Progress');
    expect(items[0].textContent).toContain('Resolved');
  });

  it('re-fetches history when refreshVersion increments or ticket input changes', async () => {
    const { fixture } = await setup();
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(1);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(101);

    fixture.componentRef.setInput('refreshVersion', 1);
    fixture.detectChanges();
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(2);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(101);

    fixture.componentRef.setInput('ticket', { ...SAMPLE_TICKET, id: 202 });
    fixture.detectChanges();
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenCalledTimes(3);
    expect(maintenanceServiceSpy.getTicketHistory).toHaveBeenLastCalledWith(202);
  });

  it('renders empty state cleanly when backend returns an empty list', async () => {
    const { fixture } = await setup({ history: [] });

    const emptyEl = fixture.nativeElement.querySelector('[data-testid="history-empty"]');
    expect(emptyEl).toBeTruthy();
    expect(emptyEl.textContent).toContain('No status history entries recorded yet.');
  });

  it('renders localized errors for 403, 404, and 500 and retries cleanly on Retry button click', async () => {
    const { fixture } = await setup();

    for (const [status, expectedText] of [
      [403, 'permission'],
      [404, 'not found'],
      [500, 'Could not load ticket history.'],
    ] as const) {
      maintenanceServiceSpy.getTicketHistory.mockReturnValueOnce(
        throwError(() => new HttpErrorResponse({ status })),
      );
      fixture.componentRef.setInput('refreshVersion', status);
      fixture.detectChanges();

      const errorEl = fixture.nativeElement.querySelector('[data-testid="history-error"]');
      expect(errorEl, `status ${status}`).toBeTruthy();
      expect(errorEl.textContent).toContain(expectedText);
    }

    maintenanceServiceSpy.getTicketHistory.mockReturnValueOnce(of(FULL_LIFECYCLE_HISTORY));
    const retryBtn = fixture.nativeElement.querySelector(
      '[data-testid="history-retry-btn"] button',
    ) as HTMLButtonElement;
    expect(retryBtn).toBeTruthy();
    retryBtn.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="history-error"]')).toBeNull();
    expect(fixture.nativeElement.querySelectorAll('[data-testid^="history-entry-"]').length).toBe(5);
  });

  it('emits closed on close button click, backdrop click, and Escape key with stopPropagation()', async () => {
    const { fixture, component } = await setup();
    const closedSpy = vi.fn();
    component.closed.subscribe(closedSpy);

    const dialog = fixture.nativeElement.querySelector('[data-testid="history-panel-dialog"]');
    expect(dialog).toBeTruthy();
    expect(dialog.getAttribute('role')).toBe('dialog');
    expect(dialog.getAttribute('aria-modal')).toBe('true');

    const closeBtn = fixture.nativeElement.querySelector(
      '[data-testid="history-close-btn"]',
    ) as HTMLButtonElement;
    closeBtn.click();
    fixture.detectChanges();
    expect(closedSpy).toHaveBeenCalledTimes(1);

    const backdrop = fixture.nativeElement.querySelector(
      '[data-testid="history-panel-backdrop"]',
    ) as HTMLElement;
    backdrop.click();
    fixture.detectChanges();
    expect(closedSpy).toHaveBeenCalledTimes(2);

    const escEvent = new KeyboardEvent('keydown', { key: 'Escape', bubbles: true });
    const stopSpy = vi.spyOn(escEvent, 'stopPropagation');
    document.dispatchEvent(escEvent);
    fixture.detectChanges();
    expect(stopSpy).toHaveBeenCalledTimes(1);
    expect(closedSpy).toHaveBeenCalledTimes(3);
  });

  it('renders DatePipe timestamps cleanly in Arabic locale mode without throwing NG0701', async () => {
    const { fixture } = await setup();
    const languageService = TestBed.inject(LanguageService);

    expect(() => {
      languageService.setLanguage('ar');
      fixture.detectChanges();
    }).not.toThrow();

    expect(fixture.nativeElement.querySelectorAll('[data-testid^="history-entry-"]').length).toBe(5);
  });

  it('uses strictly logical directional Tailwind classes for RTL compatibility', async () => {
    const { fixture } = await setup();
    const allElements = fixture.nativeElement.querySelectorAll('*');
    allElements.forEach((el: Element) => {
      const cls = typeof el.className === 'string' ? el.className : el.getAttribute('class') || '';
      expect(cls).not.toMatch(
        /\b(ml-|mr-|pl-|pr-|text-left|text-right|left-|right-|border-l|border-r)/,
      );
    });
  });
});
