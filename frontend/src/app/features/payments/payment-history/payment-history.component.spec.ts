import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { LanguageService } from '../../../core/services/language.service';
import { TokenStorageService } from '../../../core/services/token-storage.service';
import { PaymentPageResponse, PaymentResponse } from '../models/payment.model';
import { PaymentService } from '../services/payment.service';
import { PaymentHistoryComponent } from './payment-history.component';

describe('PaymentHistoryComponent (SCRUM-182 & SCRUM-183)', () => {
  let fixture: ComponentFixture<PaymentHistoryComponent>;
  let tokenStorage: TokenStorageService;
  let queryParamMap$: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let paymentServiceSpy: {
    list: ReturnType<typeof vi.fn>;
    pay: ReturnType<typeof vi.fn>;
  };

  const pendingPayment: PaymentResponse = {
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

  const overduePayment: PaymentResponse = {
    ...pendingPayment,
    id: 8,
    dueDate: '2026-11-01',
    periodStart: '2026-11-01',
    periodEnd: '2026-11-30',
    status: 'OVERDUE',
  };

  const paidPayment: PaymentResponse = {
    ...pendingPayment,
    id: 9,
    dueDate: '2026-10-01',
    periodStart: '2026-10-01',
    periodEnd: '2026-10-31',
    status: 'PAID',
    paidAt: '2026-10-02T10:00:00Z',
  };

  const pageOf = (
    items: PaymentResponse[],
    page = 0,
    totalElements = items.length,
    totalPages = items.length > 0 ? 1 : 0,
  ): PaymentPageResponse => ({
    content: items,
    page,
    size: 20,
    totalElements,
    totalPages,
  });

  const enTranslations = {
    PAYMENTS: {
      LIST: {
        TITLE: 'Payment History',
        SUBTITLE: 'View scheduled rent installments and record simulated payments.',
        LOADING: 'Loading payments...',
        EMPTY_TITLE: 'No payments found',
        EMPTY_DESCRIPTION: 'Scheduled payments will appear here once a contract is activated.',
        CONTRACT_BADGE: 'Contract #{{id}}',
        FILTERS: {
          STATUS: 'Status',
          STATUS_ALL: 'All statuses',
          FROM: 'Due from',
          TO: 'Due to',
          RESET: 'Reset',
        },
        FIELDS: {
          PERIOD: 'Billing period',
          DUE_DATE: 'Due date',
          AMOUNT: 'Amount',
          PAID_AT: 'Paid on',
          UNPAID: 'Not paid yet',
        },
        ACTIONS: {
          RECORD_PAYMENT: 'Record payment',
          DISMISS: 'Dismiss',
        },
        CONFIRM_PAY: {
          TITLE: 'Record payment #{{id}}?',
          NOTE: 'Simulated payment, no card details are collected or processed.',
          CANCEL: 'Cancel',
          CONFIRM: 'Confirm payment',
        },
        TOAST: {
          PAID: 'Payment #{{id}} recorded as PAID.',
        },
        ERRORS: {
          LOAD_FAILED: 'Could not load payments.',
          INVALID_FILTER: 'Please check your date range or filter values and try again.',
          PAY_FAILED: 'Could not record payment.',
        },
        PAGINATION: {
          PREVIOUS: 'Previous',
          NEXT: 'Next',
          SUMMARY: 'Page {{page}} of {{totalPages}} ({{total}} total)',
        },
      },
      STATUSES: {
        PENDING: 'Pending',
        PAID: 'Paid',
        OVERDUE: 'Overdue',
      },
    },
  };

  async function createComponent(
    role: string,
    queryParams: Record<string, string> = {},
    initialPage = pageOf([overduePayment, pendingPayment, paidPayment]),
  ) {
    localStorage.clear();
    queryParamMap$ = new BehaviorSubject(convertToParamMap(queryParams));
    paymentServiceSpy = {
      list: vi.fn().mockReturnValue(of(initialPage)),
      pay: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [
        PaymentHistoryComponent,
        TranslocoTestingModule.forRoot({
          langs: { en: enTranslations },
          translocoConfig: { availableLangs: ['en', 'ar'], defaultLang: 'en' },
        }),
      ],
      providers: [
        provideRouter([]),
        LanguageService,
        TokenStorageService,
        { provide: PaymentService, useValue: paymentServiceSpy },
        { provide: ActivatedRoute, useValue: { queryParamMap: queryParamMap$.asObservable() } },
      ],
    }).compileComponents();

    tokenStorage = TestBed.inject(TokenStorageService);
    tokenStorage.saveToken('user-jwt');
    tokenStorage.saveRole(role);

    fixture = TestBed.createComponent(PaymentHistoryComponent);
    fixture.detectChanges();
  }

  afterEach(() => {
    localStorage.clear();
  });

  it('reads contractId from query params, loads payments, and renders statuses including clear OVERDUE badge', async () => {
    await createComponent('BUYER_TENANT', { contractId: '42' });

    expect(paymentServiceSpy.list).toHaveBeenCalledWith({
      status: null,
      contractId: 42,
      from: null,
      to: null,
      page: 0,
      size: 20,
    });
    expect(fixture.nativeElement.querySelector('[data-testid="payment-status-8"]').textContent).toContain('Overdue');
    expect(fixture.nativeElement.querySelector('[data-testid="payment-status-8"]').className).toContain('rose');
    expect(fixture.nativeElement.textContent).toContain('EGP');
    expect(fixture.nativeElement.textContent).toContain('Not paid yet');
  });

  it('shows Record payment ONLY on PENDING and OVERDUE rows for BUYER_TENANT and OWNER, and read-only for AGENT and ADMIN', async () => {
    await createComponent('BUYER_TENANT');
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-7"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-8"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-9"]')).toBeNull();

    TestBed.resetTestingModule();
    await createComponent('OWNER');
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-7"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-8"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-9"]')).toBeNull();

    TestBed.resetTestingModule();
    await createComponent('AGENT');
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-7"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-8"]')).toBeNull();

    TestBed.resetTestingModule();
    await createComponent('ADMIN');
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-7"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-8"]')).toBeNull();
  });

  it('opens confirm dialog with simulated-payment note (no card inputs), calls pay(id), and updates row to PAID', async () => {
    await createComponent('BUYER_TENANT');
    paymentServiceSpy.pay.mockReturnValue(
      of({ ...pendingPayment, status: 'PAID', paidAt: '2026-12-15T14:30:00Z' }),
    );

    (fixture.nativeElement.querySelector('[data-testid="pay-btn-7"] button') as HTMLButtonElement).click();
    fixture.detectChanges();

    const dialog = fixture.nativeElement.querySelector('[data-testid="pay-confirm-dialog"]');
    expect(dialog).toBeTruthy();
    expect(dialog.textContent).toContain('Simulated payment, no card details');
    expect(dialog.textContent).toContain('EGP');
    expect(dialog.querySelector('input')).toBeNull();

    (fixture.nativeElement.querySelector('[data-testid="pay-confirm-btn"] button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(paymentServiceSpy.pay).toHaveBeenCalledWith(7);
    expect(fixture.nativeElement.querySelector('[data-testid="payment-status-7"]').textContent).toContain('Paid');
    expect(fixture.nativeElement.querySelector('[data-testid="pay-btn-7"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="payments-toast"]')).toBeTruthy();
  });

  it('displays backend ProblemDetail error on 409/403/404 pay failure and friendly error on 400 invalid filter', async () => {
    await createComponent('OWNER');
    paymentServiceSpy.pay.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { status: 409, title: 'Conflict', detail: 'Payment is already PAID' },
          }),
      ),
    );

    (fixture.nativeElement.querySelector('[data-testid="pay-btn-7"] button') as HTMLButtonElement).click();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[data-testid="pay-confirm-btn"] button') as HTMLButtonElement).click();
    fixture.detectChanges();

    const errorBanner = fixture.nativeElement.querySelector('[data-testid="payments-error"]');
    expect(errorBanner).toBeTruthy();
    expect(errorBanner.textContent).toContain('Payment is already PAID');

    // Trigger 400 invalid filter from backend
    paymentServiceSpy.list.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { status: 400, title: 'Bad Request', detail: "'from' date must not be after 'to' date" },
          }),
      ),
    );
    const fromInput = fixture.nativeElement.querySelector('[data-testid="filter-from"]') as HTMLInputElement;
    fromInput.value = '2027-02-01';
    fromInput.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    const filterError = fixture.nativeElement.querySelector('[data-testid="payments-error"]');
    expect(filterError).toBeTruthy();
    expect(filterError.textContent).toContain('Please check your date range or filter values');
  });

  it('filters by status and date range, paginates, and uses only logical Tailwind classes', async () => {
    await createComponent('BUYER_TENANT', {}, pageOf([pendingPayment], 0, 25, 2));

    const statusSelect = fixture.nativeElement.querySelector('[data-testid="filter-status"]') as HTMLSelectElement;
    statusSelect.value = 'OVERDUE';
    statusSelect.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(paymentServiceSpy.list).toHaveBeenLastCalledWith({
      status: 'OVERDUE',
      contractId: null,
      from: null,
      to: null,
      page: 0,
      size: 20,
    });

    const nextBtn = fixture.nativeElement.querySelector('[data-testid="pagination-next"]') as HTMLButtonElement;
    nextBtn.click();
    fixture.detectChanges();
    expect(paymentServiceSpy.list).toHaveBeenLastCalledWith({
      status: 'OVERDUE',
      contractId: null,
      from: null,
      to: null,
      page: 1,
      size: 20,
    });

    const allElements = fixture.nativeElement.querySelectorAll('*');
    allElements.forEach((el: Element) => {
      expect(el.className).not.toMatch(
        /\b(ml-|mr-|pl-|pr-|text-left|text-right|left-|right-|border-l|border-r)/,
      );
    });
  });
});
