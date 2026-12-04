import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subscription } from 'rxjs';
import { ProblemDetail } from '../../../core/api/models/problem-detail.model';
import { LanguageService } from '../../../core/services/language.service';
import { TokenStorageService } from '../../../core/services/token-storage.service';
import { UiButtonComponent } from '../../../shared/components/ui-button/ui-button.component';
import {
  PAYMENT_STATUSES,
  PaymentResponse,
  PaymentStatus,
} from '../models/payment.model';
import { PaymentService } from '../services/payment.service';

const PAGE_SIZE = 20;

function parsePositiveInt(raw: string | null): number | null {
  if (!raw || !/^\d+$/.test(raw.trim())) {
    return null;
  }
  const num = Number(raw.trim());
  return Number.isInteger(num) && num >= 1 ? num : null;
}

@Component({
  selector: 'app-payment-history',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, TranslocoPipe, UiButtonComponent],
  template: `
    <section class="mx-auto max-w-6xl space-y-6 text-start">
      <div
        class="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white ps-6 pe-6 py-6 shadow-2xs transition-colors sm:flex-row sm:items-center sm:justify-between dark:border-slate-800 dark:bg-slate-900"
      >
        <div>
          <h1 class="text-2xl font-extrabold tracking-tight text-slate-900 dark:text-slate-100">
            {{ 'PAYMENTS.LIST.TITLE' | transloco }}
          </h1>
          <p class="mt-1 text-sm text-slate-600 dark:text-slate-400">
            {{ 'PAYMENTS.LIST.SUBTITLE' | transloco }}
          </p>
        </div>

        @if (contractIdFilter(); as cid) {
          <span
            data-testid="scoped-contract-badge"
            class="inline-flex items-center rounded-full border border-emerald-200 bg-emerald-50 ps-3.5 pe-3.5 py-1 text-xs font-semibold text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300"
          >
            {{ 'PAYMENTS.LIST.CONTRACT_BADGE' | transloco: { id: cid } }}
          </span>
        }
      </div>

      @if (toastKey()) {
        <div
          role="status"
          data-testid="payments-toast"
          class="flex items-center justify-between gap-3 rounded-xl border-s-4 border-emerald-600 bg-emerald-50 ps-4 pe-4 py-3 text-sm font-medium text-emerald-800 dark:bg-emerald-950/50 dark:text-emerald-200"
        >
          <span>{{ toastKey()! | transloco: { id: toastPaymentId() } }}</span>
          <button
            type="button"
            data-testid="payments-toast-dismiss"
            (click)="dismissToast()"
            class="shrink-0 cursor-pointer rounded-md ps-2 pe-2 py-1 text-xs font-semibold text-emerald-700 transition hover:bg-emerald-100 dark:text-emerald-200 dark:hover:bg-emerald-900/60"
          >
            {{ 'PAYMENTS.LIST.ACTIONS.DISMISS' | transloco }}
          </button>
        </div>
      }

      @if (errorKey()) {
        <div
          role="alert"
          data-testid="payments-error"
          class="flex items-start justify-between gap-3 rounded-xl border-s-4 border-rose-600 bg-rose-50 ps-4 pe-4 py-3 text-sm text-rose-800 dark:bg-rose-950/50 dark:text-rose-200"
        >
          <div class="space-y-1">
            <p class="font-medium">{{ errorKey()! | transloco }}</p>
            @if (errorDetail()) {
              <p class="text-xs opacity-90">{{ errorDetail() }}</p>
            }
          </div>
          <button
            type="button"
            data-testid="payments-error-dismiss"
            (click)="dismissError()"
            class="shrink-0 cursor-pointer rounded-md ps-2 pe-2 py-1 text-xs font-semibold text-rose-700 transition hover:bg-rose-100 dark:text-rose-200 dark:hover:bg-rose-900/60"
          >
            {{ 'PAYMENTS.LIST.ACTIONS.DISMISS' | transloco }}
          </button>
        </div>
      }

      <div
        class="rounded-2xl border border-slate-200 bg-white ps-5 pe-5 py-5 shadow-2xs transition-colors dark:border-slate-800 dark:bg-slate-900"
      >
        <div class="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <div>
            <label
              for="paymentStatusFilter"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'PAYMENTS.LIST.FILTERS.STATUS' | transloco }}
            </label>
            <select
              id="paymentStatusFilter"
              data-testid="filter-status"
              [value]="statusFilter()"
              (change)="onStatusFilterChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              <option value="">{{ 'PAYMENTS.LIST.FILTERS.STATUS_ALL' | transloco }}</option>
              @for (s of statuses; track s) {
                <option [value]="s">{{ 'PAYMENTS.STATUSES.' + s | transloco }}</option>
              }
            </select>
          </div>

          <div>
            <label
              for="paymentFromFilter"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'PAYMENTS.LIST.FILTERS.FROM' | transloco }}
            </label>
            <input
              id="paymentFromFilter"
              type="date"
              data-testid="filter-from"
              [value]="fromFilter()"
              (change)="onFromFilterChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            />
          </div>

          <div>
            <label
              for="paymentToFilter"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'PAYMENTS.LIST.FILTERS.TO' | transloco }}
            </label>
            <input
              id="paymentToFilter"
              type="date"
              data-testid="filter-to"
              [value]="toFilter()"
              (change)="onToFilterChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            />
          </div>

          <div class="flex items-end justify-end">
            <button
              type="button"
              data-testid="reset-filters-btn"
              (click)="resetFilters()"
              class="cursor-pointer rounded-lg border border-slate-300 bg-white ps-3 pe-3 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              {{ 'PAYMENTS.LIST.FILTERS.RESET' | transloco }}
            </button>
          </div>
        </div>

        @if (loading()) {
          <p
            data-testid="payments-loading"
            class="mt-6 text-center text-sm text-slate-500 dark:text-slate-400"
          >
            {{ 'PAYMENTS.LIST.LOADING' | transloco }}
          </p>
        } @else if (payments().length === 0) {
          <div
            data-testid="payments-empty"
            class="mt-6 rounded-xl border border-dashed border-slate-300 p-8 text-center dark:border-slate-700"
          >
            <p class="text-base font-bold text-slate-900 dark:text-slate-100">
              {{ 'PAYMENTS.LIST.EMPTY_TITLE' | transloco }}
            </p>
            <p class="mt-1 text-sm text-slate-500 dark:text-slate-400">
              {{ 'PAYMENTS.LIST.EMPTY_DESCRIPTION' | transloco }}
            </p>
          </div>
        } @else {
          <div class="mt-6 space-y-3" data-testid="payments-list">
            @for (payment of payments(); track payment.id) {
              <article
                [attr.data-testid]="'payment-row-' + payment.id"
                class="rounded-xl border p-4 transition"
                [class]="
                  payment.status === 'OVERDUE'
                    ? 'border-rose-300 bg-rose-50/40 hover:bg-rose-50/70 dark:border-rose-800/80 dark:bg-rose-950/30 dark:hover:bg-rose-950/50'
                    : 'border-slate-200 bg-slate-50/50 hover:bg-slate-50 dark:border-slate-800 dark:bg-slate-800/40 dark:hover:bg-slate-800/70'
                "
              >
                <div class="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                  <div class="min-w-0 flex-1 space-y-2">
                    <div class="flex flex-wrap items-center gap-2">
                      <span
                        class="rounded bg-slate-200/80 ps-2 pe-2 py-0.5 text-xs font-bold text-slate-700 dark:bg-slate-700 dark:text-slate-200"
                      >
                        #{{ payment.id }}
                      </span>
                      <span
                        class="rounded bg-slate-100 ps-2 pe-2 py-0.5 text-xs font-semibold text-slate-600 dark:bg-slate-800 dark:text-slate-300"
                      >
                        {{ 'PAYMENTS.LIST.CONTRACT_BADGE' | transloco: { id: payment.contractId } }}
                      </span>
                      <span
                        class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                        [class]="statusBadgeClass(payment.status)"
                        [attr.data-testid]="'payment-status-' + payment.id"
                      >
                        {{ 'PAYMENTS.STATUSES.' + payment.status | transloco }}
                      </span>
                    </div>

                    <div
                      class="flex flex-wrap items-center gap-x-5 gap-y-1 text-xs text-slate-600 dark:text-slate-300"
                    >
                      <span>
                        {{ 'PAYMENTS.LIST.FIELDS.PERIOD' | transloco }}:
                        <strong class="font-semibold text-slate-800 dark:text-slate-100">
                          {{ payment.periodStart | date: 'mediumDate' : undefined : dateLocale() }}
                          –
                          {{ payment.periodEnd | date: 'mediumDate' : undefined : dateLocale() }}
                        </strong>
                      </span>
                      <span>
                        {{ 'PAYMENTS.LIST.FIELDS.DUE_DATE' | transloco }}:
                        <strong class="font-semibold text-slate-800 dark:text-slate-100">
                          {{ payment.dueDate | date: 'mediumDate' : undefined : dateLocale() }}
                        </strong>
                      </span>
                      <span>
                        {{ 'PAYMENTS.LIST.FIELDS.AMOUNT' | transloco }}:
                        <strong class="font-semibold text-emerald-700 dark:text-emerald-300">
                          {{ formatMoney(payment.amount, payment.currency) }}
                        </strong>
                      </span>
                      <span>
                        {{ 'PAYMENTS.LIST.FIELDS.PAID_AT' | transloco }}:
                        <strong class="font-semibold text-slate-800 dark:text-slate-100">
                          @if (payment.paidAt) {
                            {{ payment.paidAt | date: 'medium' : undefined : dateLocale() }}
                          } @else {
                            {{ 'PAYMENTS.LIST.FIELDS.UNPAID' | transloco }}
                          }
                        </strong>
                      </span>
                    </div>
                  </div>

                  <div class="flex shrink-0 flex-wrap items-center gap-2 lg:justify-end">
                    @if (canRecordPayment() && (payment.status === 'PENDING' || payment.status === 'OVERDUE')) {
                      <app-ui-button
                        variant="primary"
                        type="button"
                        [attr.data-testid]="'pay-btn-' + payment.id"
                        [disabled]="busyPaymentId() === payment.id"
                        (clicked)="openPayConfirm(payment)"
                      >
                        {{ 'PAYMENTS.LIST.ACTIONS.RECORD_PAYMENT' | transloco }}
                      </app-ui-button>
                    }
                  </div>
                </div>
              </article>
            }
          </div>

          <nav
            data-testid="payments-pagination"
            class="mt-6 flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 pt-4 dark:border-slate-800"
          >
            <button
              type="button"
              data-testid="pagination-prev"
              [disabled]="currentPage() === 0 || loading()"
              (click)="goToPage(currentPage() - 1)"
              class="cursor-pointer rounded-xl border border-slate-300 bg-white ps-4 pe-4 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              {{ 'PAYMENTS.LIST.PAGINATION.PREVIOUS' | transloco }}
            </button>
            <span class="text-xs font-semibold text-slate-600 dark:text-slate-300">
              {{
                'PAYMENTS.LIST.PAGINATION.SUMMARY'
                  | transloco
                    : {
                        page: currentPage() + 1,
                        totalPages: totalPages() > 0 ? totalPages() : 1,
                        total: totalElements(),
                      }
              }}
            </span>
            <button
              type="button"
              data-testid="pagination-next"
              [disabled]="currentPage() + 1 >= totalPages() || loading()"
              (click)="goToPage(currentPage() + 1)"
              class="cursor-pointer rounded-xl border border-slate-300 bg-white ps-4 pe-4 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              {{ 'PAYMENTS.LIST.PAGINATION.NEXT' | transloco }}
            </button>
          </nav>
        }
      </div>

      @if (pendingPayment(); as target) {
        <div
          role="dialog"
          aria-modal="true"
          data-testid="pay-confirm-dialog"
          class="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 p-4 backdrop-blur-xs"
        >
          <div
            class="w-full max-w-md space-y-4 rounded-2xl border border-slate-200 bg-white p-6 text-start shadow-xl dark:border-slate-700 dark:bg-slate-900"
          >
            <h2 class="text-lg font-bold text-slate-900 dark:text-slate-100">
              {{ 'PAYMENTS.LIST.CONFIRM_PAY.TITLE' | transloco: { id: target.id } }}
            </h2>

            <div class="space-y-1.5 rounded-xl bg-slate-50 p-3.5 text-sm dark:bg-slate-800/70">
              <p class="text-slate-700 dark:text-slate-200">
                <span class="font-semibold">{{ 'PAYMENTS.LIST.FIELDS.AMOUNT' | transloco }}:</span>
                {{ formatMoney(target.amount, target.currency) }}
              </p>
              <p class="text-slate-700 dark:text-slate-200">
                <span class="font-semibold">{{ 'PAYMENTS.LIST.FIELDS.DUE_DATE' | transloco }}:</span>
                {{ target.dueDate | date: 'mediumDate' : undefined : dateLocale() }}
              </p>
            </div>

            <p
              class="rounded-xl border border-sky-200 bg-sky-50 ps-3.5 pe-3.5 py-2.5 text-xs font-medium text-sky-800 dark:border-sky-800 dark:bg-sky-950/60 dark:text-sky-200"
            >
              {{ 'PAYMENTS.LIST.CONFIRM_PAY.NOTE' | transloco }}
            </p>

            <div class="flex flex-wrap justify-end gap-2 pt-2">
              <app-ui-button
                variant="outline"
                type="button"
                data-testid="pay-cancel-btn"
                [disabled]="busyPaymentId() === target.id"
                (clicked)="closePayConfirm()"
              >
                {{ 'PAYMENTS.LIST.CONFIRM_PAY.CANCEL' | transloco }}
              </app-ui-button>
              <app-ui-button
                variant="primary"
                type="button"
                data-testid="pay-confirm-btn"
                [disabled]="busyPaymentId() === target.id"
                (clicked)="confirmPay()"
              >
                {{ 'PAYMENTS.LIST.CONFIRM_PAY.CONFIRM' | transloco }}
              </app-ui-button>
            </div>
          </div>
        </div>
      }
    </section>
  `,
})
export class PaymentHistoryComponent implements OnInit {
  private readonly paymentService = inject(PaymentService);
  private readonly tokenStorage = inject(TokenStorageService);
  private readonly languageService = inject(LanguageService);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly statuses = PAYMENT_STATUSES;
  protected readonly payments = signal<PaymentResponse[]>([]);
  protected readonly loading = signal(false);
  protected readonly busyPaymentId = signal<number | null>(null);
  protected readonly pendingPayment = signal<PaymentResponse | null>(null);

  protected readonly contractIdFilter = signal<number | null>(null);
  protected readonly statusFilter = signal<PaymentStatus | ''>('');
  protected readonly fromFilter = signal('');
  protected readonly toFilter = signal('');

  protected readonly currentPage = signal(0);
  protected readonly totalPages = signal(0);
  protected readonly totalElements = signal(0);

  protected readonly toastKey = signal<string | null>(null);
  protected readonly toastPaymentId = signal<number | null>(null);
  protected readonly errorKey = signal<string | null>(null);
  protected readonly errorDetail = signal<string | null>(null);

  protected readonly canRecordPayment = computed(() =>
    this.tokenStorage.hasRole('BUYER_TENANT', 'OWNER'),
  );
  protected readonly dateLocale = computed(() =>
    this.languageService.currentLang() === 'ar' ? 'ar' : 'en-US',
  );

  private activeListSub?: Subscription;
  private queryParamsSub?: Subscription;

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.activeListSub?.unsubscribe();
      this.queryParamsSub?.unsubscribe();
    });
  }

  ngOnInit(): void {
    this.queryParamsSub = this.route.queryParamMap.subscribe((params) => {
      this.contractIdFilter.set(parsePositiveInt(params.get('contractId')));
      this.currentPage.set(0);
      this.loadPayments();
    });
  }

  protected onStatusFilterChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as PaymentStatus | '';
    this.statusFilter.set(value);
    this.currentPage.set(0);
    this.loadPayments();
  }

  protected onFromFilterChange(event: Event): void {
    this.fromFilter.set((event.target as HTMLInputElement).value);
    this.currentPage.set(0);
    this.loadPayments();
  }

  protected onToFilterChange(event: Event): void {
    this.toFilter.set((event.target as HTMLInputElement).value);
    this.currentPage.set(0);
    this.loadPayments();
  }

  protected resetFilters(): void {
    this.statusFilter.set('');
    this.fromFilter.set('');
    this.toFilter.set('');
    this.contractIdFilter.set(null);
    this.currentPage.set(0);
    this.loadPayments();
  }

  protected goToPage(page: number): void {
    if (page < 0 || (this.totalPages() > 0 && page >= this.totalPages())) {
      return;
    }
    this.currentPage.set(page);
    this.loadPayments();
  }

  protected openPayConfirm(payment: PaymentResponse): void {
    this.errorKey.set(null);
    this.errorDetail.set(null);
    this.pendingPayment.set(payment);
  }

  protected closePayConfirm(): void {
    if (this.busyPaymentId() !== null) {
      return;
    }
    this.pendingPayment.set(null);
  }

  protected confirmPay(): void {
    const target = this.pendingPayment();
    if (!target) {
      return;
    }
    this.busyPaymentId.set(target.id);
    this.errorKey.set(null);
    this.errorDetail.set(null);

    this.paymentService.pay(target.id).subscribe({
      next: (updated) => {
        this.payments.update((rows) => rows.map((row) => (row.id === updated.id ? updated : row)));
        this.busyPaymentId.set(null);
        this.pendingPayment.set(null);
        this.toastPaymentId.set(updated.id);
        this.toastKey.set('PAYMENTS.LIST.TOAST.PAID');
      },
      error: (err: HttpErrorResponse) => {
        this.busyPaymentId.set(null);
        this.pendingPayment.set(null);
        this.setError('PAYMENTS.LIST.ERRORS.PAY_FAILED', err);
      },
    });
  }

  protected dismissToast(): void {
    this.toastKey.set(null);
    this.toastPaymentId.set(null);
  }

  protected dismissError(): void {
    this.errorKey.set(null);
    this.errorDetail.set(null);
  }

  protected formatMoney(amount: number, currency: string): string {
    const formatted = new Intl.NumberFormat(this.dateLocale(), {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }).format(amount);
    return `${formatted} ${currency}`;
  }

  protected statusBadgeClass(status: PaymentStatus): string {
    switch (status) {
      case 'PENDING':
        return 'border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/60 dark:text-amber-300';
      case 'PAID':
        return 'border-emerald-200 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300';
      case 'OVERDUE':
        return 'border-rose-300 bg-rose-100 text-rose-800 dark:border-rose-700 dark:bg-rose-950/80 dark:text-rose-200';
    }
  }

  private loadPayments(): void {
    this.activeListSub?.unsubscribe();
    this.loading.set(true);
    this.errorKey.set(null);
    this.errorDetail.set(null);

    const status = this.statusFilter() || null;
    const from = this.fromFilter().trim() || null;
    const to = this.toFilter().trim() || null;

    this.activeListSub = this.paymentService
      .list({
        status,
        contractId: this.contractIdFilter(),
        from,
        to,
        page: this.currentPage(),
        size: PAGE_SIZE,
      })
      .subscribe({
        next: (page) => {
          this.payments.set(page.content);
          this.currentPage.set(page.page);
          this.totalPages.set(page.totalPages);
          this.totalElements.set(page.totalElements);
          this.loading.set(false);
        },
        error: (err: HttpErrorResponse) => {
          this.payments.set([]);
          this.loading.set(false);
          const key =
            err.status === 400
              ? 'PAYMENTS.LIST.ERRORS.INVALID_FILTER'
              : 'PAYMENTS.LIST.ERRORS.LOAD_FAILED';
          this.setError(key, err);
        },
      });
  }

  private setError(fallbackKey: string, err: HttpErrorResponse): void {
    const problem = err.error as ProblemDetail | null | undefined;
    this.errorKey.set(fallbackKey);
    this.errorDetail.set(problem?.detail ?? problem?.title ?? null);
  }
}
