import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { LanguageService } from '../../../core/services/language.service';
import { ContractResponse, OfferSummary } from '../models/contract.model';
import { ContractService } from '../services/contract.service';
import { CreateContractFormComponent } from './create-contract-form.component';

function futureIsoDate(daysAhead: number): string {
  const d = new Date();
  d.setDate(d.getDate() + daysAhead);
  const year = d.getFullYear();
  const month = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

describe('CreateContractFormComponent (SCRUM-180)', () => {
  let fixture: ComponentFixture<CreateContractFormComponent>;
  let router: Router;
  let queryParamMap$: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let contractServiceSpy: {
    getMyOffers: ReturnType<typeof vi.fn>;
    create: ReturnType<typeof vi.fn>;
  };

  const acceptedOffer: OfferSummary = {
    id: 100,
    propertyId: 50,
    buyerId: 20,
    amount: 15000,
    currency: 'EGP',
    status: 'ACCEPTED',
    locationName: 'Maadi',
  };

  const pendingOffer: OfferSummary = {
    ...acceptedOffer,
    id: 101,
    status: 'PENDING',
  };

  const createdContract: ContractResponse = {
    id: 42,
    offerId: 100,
    propertyId: 50,
    ownerId: 10,
    tenantId: 20,
    startDate: futureIsoDate(5),
    endDate: futureIsoDate(370),
    monthlyRent: 15000,
    currency: 'EGP',
    status: 'DRAFT',
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    locationName: 'Maadi',
    amenityNames: [],
  };

  const enTranslations = {
    CONTRACTS: {
      CREATE: {
        TITLE: 'Create Rental Contract',
        SUBTITLE: 'Set lease dates for the accepted offer.',
        LOADING: 'Loading offer details...',
        BACK_TO_OFFERS: 'Back to offers',
        OFFER_NOT_FOUND: 'Offer not found or unavailable.',
        OFFER_NOT_ACCEPTED: 'Contracts can only be created from an ACCEPTED offer.',
        SUMMARY_TITLE: 'Accepted Offer Summary',
        OFFER_ID: 'Offer',
        PROPERTY_ID: 'Property',
        TENANT_ID: 'Tenant',
        MONTHLY_RENT: 'Monthly rent',
        START_DATE: 'Start date',
        END_DATE: 'End date',
        SUBMIT: 'Create contract',
        SUBMITTING: 'Creating...',
        CANCEL: 'Cancel',
        ERRORS: {
          START_REQUIRED: 'Start date is required.',
          START_PAST: 'Start date cannot be in the past.',
          END_REQUIRED: 'End date is required.',
          END_BEFORE_START: 'End date must be after start date.',
          LOAD_FAILED: 'Could not load offer details.',
          SUBMIT_FAILED: 'Could not create contract.',
        },
      },
    },
  };

  async function createComponent(
    queryParams: Record<string, string>,
    offers: OfferSummary[] = [acceptedOffer, pendingOffer],
  ) {
    localStorage.clear();
    queryParamMap$ = new BehaviorSubject(convertToParamMap(queryParams));
    contractServiceSpy = {
      getMyOffers: vi.fn().mockReturnValue(of(offers)),
      create: vi.fn().mockReturnValue(of(createdContract)),
    };

    await TestBed.configureTestingModule({
      imports: [
        CreateContractFormComponent,
        TranslocoTestingModule.forRoot({
          langs: { en: enTranslations },
          translocoConfig: { availableLangs: ['en', 'ar'], defaultLang: 'en' },
        }),
      ],
      providers: [
        provideRouter([]),
        LanguageService,
        { provide: ContractService, useValue: contractServiceSpy },
        { provide: ActivatedRoute, useValue: { queryParamMap: queryParamMap$.asObservable() } },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
    fixture = TestBed.createComponent(CreateContractFormComponent);
    fixture.detectChanges();
  }

  afterEach(() => {
    localStorage.clear();
  });

  it('fetches offers via GET /api/offers/my, shows read-only summary and form for ACCEPTED offer', async () => {
    await createComponent({ offerId: '100' });

    expect(contractServiceSpy.getMyOffers).toHaveBeenCalledTimes(1);
    const summary = fixture.nativeElement.querySelector('[data-testid="offer-summary"]');
    expect(summary).toBeTruthy();
    expect(summary.textContent).toContain('#100');
    expect(summary.textContent).toContain('EGP');
    expect(fixture.nativeElement.querySelector('[data-testid="create-contract-form"]')).toBeTruthy();
  });

  it('hides the form and shows a clear message + link back to /offers when offer is not ACCEPTED or missing', async () => {
    await createComponent({ offerId: '101' });

    expect(fixture.nativeElement.querySelector('[data-testid="create-contract-form"]')).toBeNull();
    const guardBox = fixture.nativeElement.querySelector('[data-testid="offer-unavailable"]');
    expect(guardBox).toBeTruthy();
    expect(guardBox.textContent).toContain('ACCEPTED');
    const backLink = fixture.nativeElement.querySelector('[data-testid="back-to-offers-link"]') as HTMLAnchorElement;
    expect(backLink).toBeTruthy();
    expect(backLink.getAttribute('href')).toBe('/offers');

    TestBed.resetTestingModule();
    await createComponent({ offerId: '999' });
    expect(fixture.nativeElement.querySelector('[data-testid="create-contract-form"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="offer-unavailable"]').textContent).toContain('not found');
  });

  it('blocks submission when startDate is in the past or endDate <= startDate', async () => {
    await createComponent({ offerId: '100' });
    const startInput = fixture.nativeElement.querySelector('[data-testid="start-date-input"]') as HTMLInputElement;
    const endInput = fixture.nativeElement.querySelector('[data-testid="end-date-input"]') as HTMLInputElement;
    const formEl = fixture.nativeElement.querySelector('[data-testid="create-contract-form"]') as HTMLFormElement;

    // Past startDate
    startInput.value = futureIsoDate(-2);
    startInput.dispatchEvent(new Event('input'));
    endInput.value = futureIsoDate(30);
    endInput.dispatchEvent(new Event('input'));
    formEl.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    expect(contractServiceSpy.create).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="start-date-error"]').textContent).toContain('past');

    // endDate <= startDate
    startInput.value = futureIsoDate(10);
    startInput.dispatchEvent(new Event('input'));
    endInput.value = futureIsoDate(10);
    endInput.dispatchEvent(new Event('input'));
    formEl.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    expect(contractServiceSpy.create).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="end-date-error"]').textContent).toContain('after start date');
  });

  it('submits valid dates via ContractService.create and navigates to /contracts on success', async () => {
    await createComponent({ offerId: '100' });
    const navSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    const start = futureIsoDate(5);
    const end = futureIsoDate(370);
    const startInput = fixture.nativeElement.querySelector('[data-testid="start-date-input"]') as HTMLInputElement;
    const endInput = fixture.nativeElement.querySelector('[data-testid="end-date-input"]') as HTMLInputElement;
    const formEl = fixture.nativeElement.querySelector('[data-testid="create-contract-form"]') as HTMLFormElement;

    startInput.value = start;
    startInput.dispatchEvent(new Event('input'));
    endInput.value = end;
    endInput.dispatchEvent(new Event('input'));
    formEl.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    expect(contractServiceSpy.create).toHaveBeenCalledWith({
      offerId: 100,
      startDate: start,
      endDate: end,
    });
    expect(navSpy).toHaveBeenCalledWith(['/contracts']);
  });

  it('shows backend ProblemDetail error on 400/403/404/409 and uses only logical Tailwind classes', async () => {
    await createComponent({ offerId: '100' });
    contractServiceSpy.create.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { status: 409, title: 'Conflict', detail: 'A contract already exists for offer 100' },
          }),
      ),
    );

    const startInput = fixture.nativeElement.querySelector('[data-testid="start-date-input"]') as HTMLInputElement;
    const endInput = fixture.nativeElement.querySelector('[data-testid="end-date-input"]') as HTMLInputElement;
    const formEl = fixture.nativeElement.querySelector('[data-testid="create-contract-form"]') as HTMLFormElement;

    startInput.value = futureIsoDate(5);
    startInput.dispatchEvent(new Event('input'));
    endInput.value = futureIsoDate(370);
    endInput.dispatchEvent(new Event('input'));
    formEl.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    const errorBanner = fixture.nativeElement.querySelector('[data-testid="create-contract-error"]');
    expect(errorBanner).toBeTruthy();
    expect(errorBanner.textContent).toContain('A contract already exists for offer 100');

    const allElements = fixture.nativeElement.querySelectorAll('*');
    allElements.forEach((el: Element) => {
      expect(el.className).not.toMatch(
        /\b(ml-|mr-|pl-|pr-|text-left|text-right|left-|right-|border-l-|border-r-|border-[lr]\b)/,
      );
    });
  });
});
