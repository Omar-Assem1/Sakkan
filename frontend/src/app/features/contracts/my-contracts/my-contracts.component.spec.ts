import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { of, throwError } from 'rxjs';
import { LanguageService } from '../../../core/services/language.service';
import { TokenStorageService } from '../../../core/services/token-storage.service';
import { ContractPageResponse, ContractResponse } from '../models/contract.model';
import { ContractService } from '../services/contract.service';
import { MyContractsComponent } from './my-contracts.component';

function makeJwt(payload: Record<string, unknown>): string {
  const encode = (obj: Record<string, unknown>) =>
    btoa(JSON.stringify(obj)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${encode({ alg: 'HS256', typ: 'JWT' })}.${encode(payload)}.sig`;
}

describe('MyContractsComponent (SCRUM-181)', () => {
  let fixture: ComponentFixture<MyContractsComponent>;
  let tokenStorage: TokenStorageService;
  let contractServiceSpy: {
    list: ReturnType<typeof vi.fn>;
    activate: ReturnType<typeof vi.fn>;
  };

  const draftContract: ContractResponse = {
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

  const activeContract: ContractResponse = {
    ...draftContract,
    id: 43,
    status: 'ACTIVE',
    locationName: 'Zamalek',
  };

  const pageOf = (
    items: ContractResponse[],
    page = 0,
    totalElements = items.length,
    totalPages = items.length > 0 ? 1 : 0,
  ): ContractPageResponse => ({
    content: items,
    page,
    size: 10,
    totalElements,
    totalPages,
  });

  const enTranslations = {
    CONTRACTS: {
      LIST: {
        TITLE: 'My Contracts',
        SUBTITLE: 'Review and manage your rental contracts.',
        LOADING: 'Loading contracts...',
        EMPTY_TITLE: 'No contracts found',
        EMPTY_DESCRIPTION: 'Rental contracts will appear here once created.',
        LOCATION_FALLBACK: 'Property #{{id}}',
        FILTERS: {
          STATUS: 'Status',
          STATUS_ALL: 'All statuses',
          RESET: 'Reset',
        },
        FIELDS: {
          ROLE: 'Your role',
          PERIOD: 'Lease period',
          MONTHLY_RENT: 'Monthly rent',
        },
        ROLES: {
          OWNER: 'Owner',
          TENANT: 'Tenant',
          AGENT: 'Agent',
          ADMIN: 'Admin',
        },
        ACTIONS: {
          ACTIVATE: 'Activate',
          VIEW_PAYMENTS: 'View payments',
          DISMISS: 'Dismiss',
        },
        CONFIRM_ACTIVATE: {
          TITLE: 'Activate contract #{{id}}?',
          BODY: 'Activating this contract transitions it to ACTIVE and generates the monthly payment schedule.',
          CANCEL: 'Cancel',
          CONFIRM: 'Confirm activation',
        },
        TOAST: {
          ACTIVATED: 'Contract #{{id}} activated and payment schedule created.',
        },
        ERRORS: {
          LOAD_FAILED: 'Could not load contracts.',
          ACTIVATE_FAILED: 'Could not activate contract.',
        },
        PAGINATION: {
          PREVIOUS: 'Previous',
          NEXT: 'Next',
          SUMMARY: 'Page {{page}} of {{totalPages}} ({{total}} total)',
        },
      },
      STATUSES: {
        DRAFT: 'Draft',
        ACTIVE: 'Active',
        COMPLETED: 'Completed',
        TERMINATED: 'Terminated',
      },
    },
  };

  async function createComponent(role: string, userId: number, initialPage = pageOf([draftContract, activeContract])) {
    localStorage.clear();
    contractServiceSpy = {
      list: vi.fn().mockReturnValue(of(initialPage)),
      activate: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [
        MyContractsComponent,
        TranslocoTestingModule.forRoot({
          langs: { en: enTranslations },
          translocoConfig: { availableLangs: ['en', 'ar'], defaultLang: 'en' },
        }),
      ],
      providers: [
        provideRouter([]),
        LanguageService,
        TokenStorageService,
        { provide: ContractService, useValue: contractServiceSpy },
      ],
    }).compileComponents();

    tokenStorage = TestBed.inject(TokenStorageService);
    tokenStorage.saveToken(makeJwt({ sub: String(userId), roles: [role] }));
    tokenStorage.saveRole(role);

    fixture = TestBed.createComponent(MyContractsComponent);
    fixture.detectChanges();
  }

  afterEach(() => {
    localStorage.clear();
  });

  it('loads contracts on init and displays locationName, role label, rent with currency, status badges, and View payments link on ACTIVE only', async () => {
    await createComponent('OWNER', 10);

    expect(contractServiceSpy.list).toHaveBeenCalledWith({ status: null, page: 0, size: 10 });
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Maadi');
    expect(text).toContain('Zamalek');
    expect(text).toContain('EGP');
    expect(text).toContain('Owner');

    expect(fixture.nativeElement.querySelector('[data-testid="contract-status-42"]').textContent).toContain('Draft');
    expect(fixture.nativeElement.querySelector('[data-testid="contract-status-43"]').textContent).toContain('Active');

    expect(fixture.nativeElement.querySelector('[data-testid="view-payments-42"]')).toBeNull();
    const paymentsLink = fixture.nativeElement.querySelector('[data-testid="view-payments-43"]') as HTMLAnchorElement;
    expect(paymentsLink).toBeTruthy();
    expect(paymentsLink.getAttribute('href')).toBe('/payments?contractId=43');
  });

  it('shows Activate button ONLY on DRAFT rows for OWNER/AGENT and hides it for BUYER_TENANT and ADMIN', async () => {
    await createComponent('OWNER', 10);
    expect(fixture.nativeElement.querySelector('[data-testid="activate-btn-42"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="activate-btn-43"]')).toBeNull();

    TestBed.resetTestingModule();
    await createComponent('AGENT', 11);
    expect(fixture.nativeElement.querySelector('[data-testid="activate-btn-42"]')).toBeTruthy();

    TestBed.resetTestingModule();
    await createComponent('BUYER_TENANT', 20);
    expect(fixture.nativeElement.querySelector('[data-testid="activate-btn-42"]')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Tenant');

    TestBed.resetTestingModule();
    await createComponent('ADMIN', 1);
    expect(fixture.nativeElement.querySelector('[data-testid="activate-btn-42"]')).toBeNull();
  });

  it('opens confirm dialog on Activate click and updates the row to ACTIVE on confirm', async () => {
    await createComponent('OWNER', 10);
    contractServiceSpy.activate.mockReturnValue(of({ ...draftContract, status: 'ACTIVE' }));

    const activateBtn = fixture.nativeElement.querySelector(
      '[data-testid="activate-btn-42"] button',
    ) as HTMLButtonElement;
    activateBtn.click();
    fixture.detectChanges();

    const dialog = fixture.nativeElement.querySelector('[data-testid="activate-confirm-dialog"]');
    expect(dialog).toBeTruthy();
    expect(dialog.textContent).toContain('monthly payment schedule');

    const confirmBtn = fixture.nativeElement.querySelector(
      '[data-testid="activate-confirm-btn"] button',
    ) as HTMLButtonElement;
    confirmBtn.click();
    fixture.detectChanges();

    expect(contractServiceSpy.activate).toHaveBeenCalledWith(42);
    expect(fixture.nativeElement.querySelector('[data-testid="contract-status-42"]').textContent).toContain('Active');
    expect(fixture.nativeElement.querySelector('[data-testid="view-payments-42"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="contracts-toast"]')).toBeTruthy();
  });

  it('displays backend ProblemDetail message when activation fails with 409 or 403', async () => {
    await createComponent('OWNER', 10);
    contractServiceSpy.activate.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { status: 409, title: 'Conflict', detail: 'Contract is already ACTIVE' },
          }),
      ),
    );

    (
      fixture.nativeElement.querySelector('[data-testid="activate-btn-42"] button') as HTMLButtonElement
    ).click();
    fixture.detectChanges();
    (
      fixture.nativeElement.querySelector('[data-testid="activate-confirm-btn"] button') as HTMLButtonElement
    ).click();
    fixture.detectChanges();

    const errorBanner = fixture.nativeElement.querySelector('[data-testid="contracts-error"]');
    expect(errorBanner).toBeTruthy();
    expect(errorBanner.textContent).toContain('Contract is already ACTIVE');
  });

  it('filters by status, paginates, and shows empty state when no contracts returned', async () => {
    await createComponent('OWNER', 10, pageOf([draftContract], 0, 12, 2));

    const select = fixture.nativeElement.querySelector('[data-testid="filter-status"]') as HTMLSelectElement;
    select.value = 'ACTIVE';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(contractServiceSpy.list).toHaveBeenLastCalledWith({ status: 'ACTIVE', page: 0, size: 10 });

    const nextBtn = fixture.nativeElement.querySelector('[data-testid="pagination-next"]') as HTMLButtonElement;
    nextBtn.click();
    fixture.detectChanges();

    expect(contractServiceSpy.list).toHaveBeenLastCalledWith({ status: 'ACTIVE', page: 1, size: 10 });

    contractServiceSpy.list.mockReturnValue(of(pageOf([])));
    const resetBtn = fixture.nativeElement.querySelector('[data-testid="reset-filters-btn"]') as HTMLButtonElement;
    resetBtn.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="contracts-empty"]')).toBeTruthy();
  });

  it('uses only logical Tailwind classes (zero physical directional classes)', async () => {
    await createComponent('OWNER', 10);
    const allElements = fixture.nativeElement.querySelectorAll('*');
    allElements.forEach((el: Element) => {
      expect(el.className).not.toMatch(
        /\b(ml-|mr-|pl-|pr-|text-left|text-right|left-|right-|border-l|border-r)/,
      );
    });
  });
});
