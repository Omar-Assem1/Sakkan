import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { LeadsInboxComponent } from './leads-inbox.component';
import { LeadService } from '../services/lead.service';
import { LeadPageResponse, LeadResponse } from '../models/lead.model';

const TEST_TRANSLATIONS = {
  en: {
    LEADS: {
      TITLE: 'Leads Inbox',
      SUBTITLE: 'Track WhatsApp inquiries on your listings and update their status.',
      FILTER_ALL: 'All',
      TABLE: {
        LISTING: 'Listing',
        USER: 'User',
        TIME: 'Time',
        STATUS: 'Status',
        ACTIONS: 'Actions',
      },
      STATUS: {
        NEW: 'New',
        CONTACTED: 'Contacted',
        CLOSED: 'Closed',
      },
      ACTIONS: {
        MARK_CONTACTED: 'Mark Contacted',
        CLOSE: 'Close',
      },
      PAGINATION: {
        PREVIOUS: 'Previous',
        NEXT: 'Next',
      },
      EMPTY: {
        TITLE: 'No leads yet',
        DESCRIPTION: 'WhatsApp inquiries on your listings will appear here.',
      },
      ERRORS: {
        LOAD_FAILED: 'Could not load leads. Please try again.',
        UPDATE_FAILED: 'Could not update lead status. Please try again.',
      },
    },
  },
};

function makeLead(overrides: Partial<LeadResponse> = {}): LeadResponse {
  return {
    id: 1,
    propertyId: 10,
    propertyTitle: 'Zamalek Apartment',
    userId: 22,
    userName: 'kareem',
    userEmail: 'kareem@example.test',
    userPhone: '+201000000001',
    status: 'NEW',
    createdAt: '2026-11-30T10:00:00Z',
    updatedAt: '2026-11-30T10:00:00Z',
    ...overrides,
  };
}

describe('LeadsInboxComponent', () => {
  let fixture: ComponentFixture<LeadsInboxComponent>;
  let component: LeadsInboxComponent;
  let leadServiceMock: {
    getLeads: ReturnType<typeof vi.fn>;
    updateLeadStatus: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    leadServiceMock = {
      getLeads: vi.fn().mockReturnValue(
        of<LeadPageResponse>({
          content: [makeLead()],
          page: 0,
          size: 10,
          totalElements: 1,
          totalPages: 1,
        }),
      ),
      updateLeadStatus: vi.fn().mockReturnValue(of(makeLead({ status: 'CONTACTED' }))),
    };

    await TestBed.configureTestingModule({
      imports: [
        LeadsInboxComponent,
        TranslocoTestingModule.forRoot({
          langs: TEST_TRANSLATIONS,
          translocoConfig: { availableLangs: ['en'], defaultLang: 'en' },
        }),
      ],
      providers: [
        provideRouter([]),
        { provide: LeadService, useValue: leadServiceMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(LeadsInboxComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('loads and displays leads on init', () => {
    expect(leadServiceMock.getLeads).toHaveBeenCalledWith(null, 0, 10);
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Zamalek Apartment');
    expect(text).toContain('kareem');
    expect(text).toContain('New');
  });

  it('filters leads by status when filter changes', () => {
    component.onFilterStatus('CONTACTED');
    expect(leadServiceMock.getLeads).toHaveBeenCalledWith('CONTACTED', 0, 10);
  });

  it('updates lead status in place when action succeeds', () => {
    component.onUpdateStatus(1, 'CONTACTED');
    expect(leadServiceMock.updateLeadStatus).toHaveBeenCalledWith(1, 'CONTACTED');
    expect(component.leads()[0].status).toBe('CONTACTED');
  });

  it('renders empty state when no leads are returned', () => {
    leadServiceMock.getLeads.mockReturnValue(
      of<LeadPageResponse>({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 }),
    );
    component.loadLeads(0);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('No leads yet');
  });

  it('shows error banner when loading leads fails', () => {
    leadServiceMock.getLeads.mockReturnValue(throwError(() => new Error('500')));
    component.loadLeads(0);
    fixture.detectChanges();

    expect(component.errorMessage()).toBe('LEADS.ERRORS.LOAD_FAILED');
  });
});
