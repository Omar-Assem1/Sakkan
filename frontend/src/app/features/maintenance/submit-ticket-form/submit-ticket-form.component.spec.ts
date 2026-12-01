import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { of, throwError } from 'rxjs';
import { MaintenanceTicketResponse } from '../models/maintenance.model';
import { MaintenanceService } from '../services/maintenance.service';
import { SubmitTicketFormComponent } from './submit-ticket-form.component';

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
      FORM: {
        TITLE: 'Submit Maintenance Request',
        SUBTITLE: 'Report a maintenance issue for a property under your active lease.',
        PROPERTY_BADGE: 'Property #{{ id }}',
        PROPERTY_ID_LABEL: 'Property ID',
        PROPERTY_ID_PLACEHOLDER: 'Enter your leased property ID',
        PROPERTY_ID_HINT: 'You must hold an active rental contract on this property.',
        CATEGORY_LABEL: 'Category',
        CATEGORY_PLACEHOLDER: 'Select a category',
        PRIORITY_LABEL: 'Priority',
        TITLE_LABEL: 'Issue Title',
        TITLE_PLACEHOLDER: 'Brief summary of the issue',
        DESCRIPTION_LABEL: 'Description',
        DESCRIPTION_PLACEHOLDER: 'Describe the issue and location in detail',
        PREFERRED_VISIT_TIME_LABEL: 'Preferred Visit Time (optional)',
        PREFERRED_VISIT_TIME_PLACEHOLDER: 'e.g., Weekdays 18:00-20:00',
        SUBMIT: 'Submit Ticket',
        SUBMITTING: 'Submitting...',
        CANCEL: 'Cancel',
        BACK_TO_TICKETS: 'Back to Maintenance Tickets',
        SUCCESS: 'Maintenance ticket #{{ id }} has been submitted.',
        VIEW_TICKETS: 'View Maintenance Tickets',
        DISMISS: 'Dismiss',
        VALIDATION: {
          PROPERTY_ID_REQUIRED: 'Property ID is required.',
          PROPERTY_ID_POSITIVE: 'Property ID must be a positive whole number.',
          CATEGORY_REQUIRED: 'Please select a category.',
          PRIORITY_REQUIRED: 'Please select a priority.',
          TITLE_REQUIRED: 'Title is required.',
          TITLE_MAXLENGTH: 'Title cannot exceed 150 characters.',
          DESCRIPTION_REQUIRED: 'Description is required.',
          DESCRIPTION_MAXLENGTH: 'Description cannot exceed 2000 characters.',
          VISIT_TIME_MAXLENGTH: 'Preferred visit time cannot exceed 200 characters.',
        },
      },
      ERRORS: {
        NO_ACTIVE_CONTRACT: 'You need an active rental contract on this property to submit a ticket.',
        VALIDATION_400: 'Please check your request fields and try again.',
        UNAUTHORIZED_401: 'Please sign in to submit a maintenance ticket.',
        GENERIC: 'Could not submit your maintenance ticket. Please try again.',
      },
    },
  },
};

describe('SubmitTicketFormComponent', () => {
  let maintenanceServiceSpy: { createTicket: ReturnType<typeof vi.fn> };

  const createdTicket: MaintenanceTicketResponse = {
    id: 301,
    propertyId: 50,
    contractId: 12,
    tenantId: 7,
    assignedStaffId: null,
    category: 'PLUMBING',
    priority: 'HIGH',
    status: 'OPEN',
    title: 'Kitchen sink leak',
    description: 'Water drips steadily from the drain trap.',
    preferredVisitTime: null,
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
  };

  async function setup(options?: {
    routePropertyId?: string | null;
    queryPropertyId?: string | null;
    propertyIdInput?: number | null;
    embedded?: boolean;
  }): Promise<{ fixture: ComponentFixture<SubmitTicketFormComponent>; component: SubmitTicketFormComponent }> {
    maintenanceServiceSpy = {
      createTicket: vi.fn().mockReturnValue(of(createdTicket)),
    };

    const routeParams: Record<string, string> = {};
    if (options?.routePropertyId != null) {
      routeParams['propertyId'] = options.routePropertyId;
    }
    const queryParams: Record<string, string> = {};
    if (options?.queryPropertyId != null) {
      queryParams['propertyId'] = options.queryPropertyId;
    }

    await TestBed.configureTestingModule({
      imports: [
        SubmitTicketFormComponent,
        TranslocoTestingModule.forRoot({
          langs: TEST_TRANSLATIONS,
          translocoConfig: { availableLangs: ['en'], defaultLang: 'en' },
        }),
      ],
      providers: [
        provideRouter([]),
        { provide: MaintenanceService, useValue: maintenanceServiceSpy },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: convertToParamMap(routeParams),
              queryParamMap: convertToParamMap(queryParams),
            },
          },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(SubmitTicketFormComponent);
    if (options?.propertyIdInput !== undefined) {
      fixture.componentRef.setInput('propertyIdInput', options.propertyIdInput);
    }
    if (options?.embedded !== undefined) {
      fixture.componentRef.setInput('embedded', options.embedded);
    }
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance };
  }

  function setInputValue(fixture: ComponentFixture<SubmitTicketFormComponent>, selector: string, value: string): void {
    const el = fixture.nativeElement.querySelector(selector) as HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement;
    expect(el, `element ${selector}`).toBeTruthy();
    el.value = value;
    el.dispatchEvent(new Event(el.tagName === 'SELECT' ? 'change' : 'input'));
    el.dispatchEvent(new Event('blur'));
    fixture.detectChanges();
  }

  function submitForm(fixture: ComponentFixture<SubmitTicketFormComponent>): void {
    const form = fixture.nativeElement.querySelector('form') as HTMLFormElement;
    expect(form).toBeTruthy();
    form.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  it('should block submission and show validation errors when required fields are missing', async () => {
    const { fixture } = await setup();

    submitForm(fixture);

    expect(maintenanceServiceSpy.createTicket).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="property-id-error"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="category-error"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="title-error"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="description-error"]')).toBeTruthy();
  });

  it('should reject whitespace-only title and description', async () => {
    const { fixture } = await setup();

    setInputValue(fixture, '[data-testid="property-id-input"]', '50');
    setInputValue(fixture, '[data-testid="category-select"]', 'PLUMBING');
    setInputValue(fixture, '[data-testid="title-input"]', '     ');
    setInputValue(fixture, '[data-testid="description-input"]', '   \t  ');
    submitForm(fixture);

    expect(maintenanceServiceSpy.createTicket).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="title-error"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="description-error"]')).toBeTruthy();
  });

  it('should enforce maximum lengths on title (150), description (2000), and preferredVisitTime (200)', async () => {
    const { fixture } = await setup();

    setInputValue(fixture, '[data-testid="property-id-input"]', '50');
    setInputValue(fixture, '[data-testid="category-select"]', 'ELECTRICAL');
    setInputValue(fixture, '[data-testid="title-input"]', 'a'.repeat(151));
    setInputValue(fixture, '[data-testid="description-input"]', 'b'.repeat(2001));
    setInputValue(fixture, '[data-testid="visit-time-input"]', 'c'.repeat(201));
    submitForm(fixture);

    expect(maintenanceServiceSpy.createTicket).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="title-error"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="description-error"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="visit-time-error"]')).toBeTruthy();
  });

  it('should submit trimmed payload in routed mode, convert blank visit time to null, show success banner, and reset', async () => {
    const { fixture } = await setup();

    setInputValue(fixture, '[data-testid="property-id-input"]', '50');
    setInputValue(fixture, '[data-testid="category-select"]', 'PLUMBING');
    setInputValue(fixture, '[data-testid="priority-select"]', 'HIGH');
    setInputValue(fixture, '[data-testid="title-input"]', '  Kitchen sink leak  ');
    setInputValue(fixture, '[data-testid="description-input"]', '  Water drips steadily from the drain trap.  ');
    setInputValue(fixture, '[data-testid="visit-time-input"]', '   ');
    submitForm(fixture);

    expect(maintenanceServiceSpy.createTicket).toHaveBeenCalledWith({
      propertyId: 50,
      category: 'PLUMBING',
      priority: 'HIGH',
      title: 'Kitchen sink leak',
      description: 'Water drips steadily from the drain trap.',
      preferredVisitTime: null,
    });

    const successEl = fixture.nativeElement.querySelector('[data-testid="submit-ticket-success"]');
    expect(successEl).toBeTruthy();
    expect(successEl.textContent).toContain('301');

    const titleInput = fixture.nativeElement.querySelector('[data-testid="title-input"]') as HTMLInputElement;
    expect(titleInput.value).toBe('');
  });

  it('should prefill and lock propertyId when provided via route param', async () => {
    const { fixture } = await setup({ routePropertyId: '50' });

    expect(fixture.nativeElement.querySelector('[data-testid="property-id-input"]')).toBeNull();
    const badge = fixture.nativeElement.querySelector('[data-testid="locked-property-badge"]');
    expect(badge).toBeTruthy();
    expect(badge.textContent).toContain('50');

    setInputValue(fixture, '[data-testid="category-select"]', 'HVAC');
    setInputValue(fixture, '[data-testid="title-input"]', 'AC not cooling');
    setInputValue(fixture, '[data-testid="description-input"]', 'Living room AC blows warm air.');
    submitForm(fixture);

    expect(maintenanceServiceSpy.createTicket).toHaveBeenCalledWith(
      expect.objectContaining({ propertyId: 50, category: 'HVAC', priority: 'MEDIUM' }),
    );
  });

  it('should support embedded modal mode, emit ticketCreated on submit, and emit cancelled on cancel click', async () => {
    const { fixture, component } = await setup({ propertyIdInput: 50, embedded: true });
    const createdSpy = vi.fn();
    const cancelledSpy = vi.fn();
    component.ticketCreated.subscribe(createdSpy);
    component.cancelled.subscribe(cancelledSpy);

    expect(fixture.nativeElement.querySelector('[data-testid="property-id-input"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="locked-property-badge"]')).toBeTruthy();

    setInputValue(fixture, '[data-testid="category-select"]', 'PLUMBING');
    setInputValue(fixture, '[data-testid="priority-select"]', 'HIGH');
    setInputValue(fixture, '[data-testid="title-input"]', 'Kitchen sink leak');
    setInputValue(fixture, '[data-testid="description-input"]', 'Water drips steadily from the drain trap.');
    submitForm(fixture);

    expect(createdSpy).toHaveBeenCalledWith(createdTicket);

    const cancelBtn = fixture.nativeElement.querySelector('[data-testid="cancel-btn"] button') as HTMLButtonElement;
    expect(cancelBtn).toBeTruthy();
    cancelBtn.click();
    fixture.detectChanges();

    expect(cancelledSpy).toHaveBeenCalledTimes(1);
  });

  it('should show 403 no-active-contract error with backend detail, preserve inputs, and allow dismiss', async () => {
    const { fixture } = await setup();
    maintenanceServiceSpy.createTicket.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 403,
            error: {
              title: 'Forbidden',
              status: 403,
              detail: 'An active rental contract on this property is required',
            },
          }),
      ),
    );

    setInputValue(fixture, '[data-testid="property-id-input"]', '50');
    setInputValue(fixture, '[data-testid="category-select"]', 'PLUMBING');
    setInputValue(fixture, '[data-testid="title-input"]', 'Kitchen sink leak');
    setInputValue(fixture, '[data-testid="description-input"]', 'Water drips under sink.');
    submitForm(fixture);

    const errorEl = fixture.nativeElement.querySelector('[data-testid="submit-ticket-error"]');
    expect(errorEl).toBeTruthy();
    expect(errorEl.textContent).toContain('active rental contract');

    const titleInput = fixture.nativeElement.querySelector('[data-testid="title-input"]') as HTMLInputElement;
    expect(titleInput.value).toBe('Kitchen sink leak');

    const dismissBtn = fixture.nativeElement.querySelector('[data-testid="dismiss-error-btn"]') as HTMLButtonElement;
    expect(dismissBtn).toBeTruthy();
    dismissBtn.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="submit-ticket-error"]')).toBeNull();
  });

  it('should display 400 validation error feedback while preserving user inputs', async () => {
    const { fixture } = await setup();
    maintenanceServiceSpy.createTicket.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: {
              title: 'Bad Request',
              status: 400,
              detail: 'Invalid ticket payload',
            },
          }),
      ),
    );

    setInputValue(fixture, '[data-testid="property-id-input"]', '50');
    setInputValue(fixture, '[data-testid="category-select"]', 'GENERAL');
    setInputValue(fixture, '[data-testid="title-input"]', 'Door latch loose');
    setInputValue(fixture, '[data-testid="description-input"]', 'Front door latch sticks.');
    submitForm(fixture);

    const errorEl = fixture.nativeElement.querySelector('[data-testid="submit-ticket-error"]');
    expect(errorEl).toBeTruthy();
    expect(errorEl.textContent).toContain('Invalid ticket payload');

    const descInput = fixture.nativeElement.querySelector('[data-testid="description-input"]') as HTMLTextAreaElement;
    expect(descInput.value).toBe('Front door latch sticks.');
  });

  it('should use only logical directional Tailwind classes for RTL compatibility', async () => {
    const { fixture } = await setup();
    const allElements = fixture.nativeElement.querySelectorAll('*');
    allElements.forEach((el: Element) => {
      if (typeof el.className === 'string') {
        expect(el.className).not.toMatch(
          /\b(ml-|mr-|pl-|pr-|text-left|text-right|left-|right-|border-l|border-r)/,
        );
      }
    });
  });
});
