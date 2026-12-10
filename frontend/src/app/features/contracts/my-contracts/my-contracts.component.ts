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
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subscription } from 'rxjs';
import { ProblemDetail } from '../../../core/api/models/problem-detail.model';
import { LanguageService } from '../../../core/services/language.service';
import { TokenStorageService } from '../../../core/services/token-storage.service';
import { UiButtonComponent } from '../../../shared/components/ui-button/ui-button.component';
import {
  CONTRACT_STATUSES,
  ContractResponse,
  ContractStatus,
} from '../models/contract.model';
import { ContractService } from '../services/contract.service';

const PAGE_SIZE = 10;

@Component({
  selector: 'app-my-contracts',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, TranslocoPipe, UiButtonComponent],
  template: `
    <section class="mx-auto max-w-6xl space-y-6 text-start">
      <div
        class="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white ps-6 pe-6 py-6 shadow-2xs transition-colors sm:flex-row sm:items-center sm:justify-between dark:border-slate-800 dark:bg-slate-900"
      >
        <div>
          <h1 class="text-2xl font-extrabold tracking-tight text-slate-900 dark:text-slate-100">
            {{ 'CONTRACTS.LIST.TITLE' | transloco }}
          </h1>
          <p class="mt-1 text-sm text-slate-600 dark:text-slate-400">
            {{ 'CONTRACTS.LIST.SUBTITLE' | transloco }}
          </p>
        </div>
      </div>

      @if (toastKey()) {
        <div
          role="status"
          data-testid="contracts-toast"
          class="flex items-center justify-between gap-3 rounded-xl border-s-4 border-emerald-600 bg-emerald-50 ps-4 pe-4 py-3 text-sm font-medium text-emerald-800 dark:bg-emerald-950/50 dark:text-emerald-200"
        >
          <span>{{ toastKey()! | transloco: { id: toastContractId() } }}</span>
          <button
            type="button"
            data-testid="contracts-toast-dismiss"
            (click)="dismissToast()"
            class="shrink-0 cursor-pointer rounded-md ps-2 pe-2 py-1 text-xs font-semibold text-emerald-700 transition hover:bg-emerald-100 dark:text-emerald-200 dark:hover:bg-emerald-900/60"
          >
            {{ 'CONTRACTS.LIST.ACTIONS.DISMISS' | transloco }}
          </button>
        </div>
      }

      @if (errorKey()) {
        <div
          role="alert"
          data-testid="contracts-error"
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
            data-testid="contracts-error-dismiss"
            (click)="dismissError()"
            class="shrink-0 cursor-pointer rounded-md ps-2 pe-2 py-1 text-xs font-semibold text-rose-700 transition hover:bg-rose-100 dark:text-rose-200 dark:hover:bg-rose-900/60"
          >
            {{ 'CONTRACTS.LIST.ACTIONS.DISMISS' | transloco }}
          </button>
        </div>
      }

      <div
        class="rounded-2xl border border-slate-200 bg-white ps-5 pe-5 py-5 shadow-2xs transition-colors dark:border-slate-800 dark:bg-slate-900"
      >
        <div class="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div class="w-full sm:max-w-xs">
            <label
              for="contractStatusFilter"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'CONTRACTS.LIST.FILTERS.STATUS' | transloco }}
            </label>
            <select
              id="contractStatusFilter"
              data-testid="filter-status"
              [value]="statusFilter()"
              (change)="onStatusFilterChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              <option value="">{{ 'CONTRACTS.LIST.FILTERS.STATUS_ALL' | transloco }}</option>
              @for (s of statuses; track s) {
                <option [value]="s">{{ 'CONTRACTS.STATUSES.' + s | transloco }}</option>
              }
            </select>
          </div>

          <button
            type="button"
            data-testid="reset-filters-btn"
            (click)="resetFilters()"
            class="cursor-pointer rounded-lg border border-slate-300 bg-white ps-3 pe-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            {{ 'CONTRACTS.LIST.FILTERS.RESET' | transloco }}
          </button>
        </div>

        @if (loading()) {
          <p
            data-testid="contracts-loading"
            class="mt-6 text-center text-sm text-slate-500 dark:text-slate-400"
          >
            {{ 'CONTRACTS.LIST.LOADING' | transloco }}
          </p>
        } @else if (contracts().length === 0) {
          <div
            data-testid="contracts-empty"
            class="mt-6 rounded-xl border border-dashed border-slate-300 p-8 text-center dark:border-slate-700"
          >
            <p class="text-base font-bold text-slate-900 dark:text-slate-100">
              {{ 'CONTRACTS.LIST.EMPTY_TITLE' | transloco }}
            </p>
            <p class="mt-1 text-sm text-slate-500 dark:text-slate-400">
              {{ 'CONTRACTS.LIST.EMPTY_DESCRIPTION' | transloco }}
            </p>
          </div>
        } @else {
          <div class="mt-6 space-y-3" data-testid="contracts-list">
            @for (contract of contracts(); track contract.id) {
              <article
                [attr.data-testid]="'contract-row-' + contract.id"
                class="rounded-xl border border-slate-200 bg-slate-50/50 p-4 transition hover:bg-slate-50 dark:border-slate-800 dark:bg-slate-800/40 dark:hover:bg-slate-800/70"
              >
                <div class="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                  <div class="min-w-0 flex-1 space-y-2">
                    <div class="flex flex-wrap items-center gap-2">
                      <span
                        class="rounded bg-slate-200/80 ps-2 pe-2 py-0.5 text-xs font-bold text-slate-700 dark:bg-slate-700 dark:text-slate-200"
                      >
                        #{{ contract.id }}
                      </span>
                      <span
                        class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                        [class]="statusBadgeClass(contract.status)"
                        [attr.data-testid]="'contract-status-' + contract.id"
                      >
                        {{ 'CONTRACTS.STATUSES.' + contract.status | transloco }}
                      </span>
                      <span
                        class="inline-flex rounded-full border border-slate-200 bg-white ps-2.5 pe-2.5 py-0.5 text-xs font-medium text-slate-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300"
                        [attr.data-testid]="'contract-role-' + contract.id"
                      >
                        {{ 'CONTRACTS.LIST.FIELDS.ROLE' | transloco }}:
                        {{ viewerRoleKey(contract) | transloco }}
                      </span>
                    </div>

                    <h2 class="text-base font-bold text-slate-900 dark:text-slate-100">
                      @if (contract.locationName) {
                        {{ contract.locationName }}
                      } @else {
                        {{ 'CONTRACTS.LIST.LOCATION_FALLBACK' | transloco: { id: contract.propertyId } }}
                      }
                    </h2>

                    <div
                      class="flex flex-wrap items-center gap-x-5 gap-y-1 text-xs text-slate-600 dark:text-slate-300"
                    >
                      <span>
                        {{ 'CONTRACTS.LIST.FIELDS.PERIOD' | transloco }}:
                        <strong class="font-semibold text-slate-800 dark:text-slate-100">
                          {{ contract.startDate | date: 'mediumDate' : undefined : dateLocale() }}
                          –
                          {{ contract.endDate | date: 'mediumDate' : undefined : dateLocale() }}
                        </strong>
                      </span>
                      <span>
                        {{ 'CONTRACTS.LIST.FIELDS.MONTHLY_RENT' | transloco }}:
                        <strong class="font-semibold text-emerald-700 dark:text-emerald-300">
                          {{ formatMoney(contract.monthlyRent, contract.currency) }}
                        </strong>
                      </span>
                    </div>
                  </div>

                  <div class="flex shrink-0 flex-wrap items-center gap-2 lg:justify-end">
                    @if (canActivate() && contract.status === 'DRAFT') {
                      <app-ui-button
                        variant="primary"
                        type="button"
                        [attr.data-testid]="'activate-btn-' + contract.id"
                        [disabled]="busyContractId() === contract.id"
                        (clicked)="openActivateConfirm(contract)"
                      >
                        {{ 'CONTRACTS.LIST.ACTIONS.ACTIVATE' | transloco }}
                      </app-ui-button>
                    }

                    @if (contract.status === 'ACTIVE') {
                      <a
                        routerLink="/payments"
                        [queryParams]="{ contractId: contract.id }"
                        [attr.data-testid]="'view-payments-' + contract.id"
                        class="inline-flex items-center justify-center rounded-xl border border-slate-300 bg-white ps-4 pe-4 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800"
                      >
                        {{ 'CONTRACTS.LIST.ACTIONS.VIEW_PAYMENTS' | transloco }}
                      </a>
                    }
                  </div>
                </div>
              </article>
            }
          </div>

          <nav
            data-testid="contracts-pagination"
            class="mt-6 flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 pt-4 dark:border-slate-800"
          >
            <button
              type="button"
              data-testid="pagination-prev"
              [disabled]="currentPage() === 0 || loading()"
              (click)="goToPage(currentPage() - 1)"
              class="cursor-pointer rounded-xl border border-slate-300 bg-white ps-4 pe-4 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              {{ 'CONTRACTS.LIST.PAGINATION.PREVIOUS' | transloco }}
            </button>
            <span class="text-xs font-semibold text-slate-600 dark:text-slate-300">
              {{
                'CONTRACTS.LIST.PAGINATION.SUMMARY'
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
              {{ 'CONTRACTS.LIST.PAGINATION.NEXT' | transloco }}
            </button>
          </nav>
        }
      </div>

      @if (pendingActivation(); as target) {
        <div
          role="dialog"
          aria-modal="true"
          data-testid="activate-confirm-dialog"
          class="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 p-4 backdrop-blur-xs"
        >
          <div
            class="w-full max-w-md space-y-4 rounded-2xl border border-slate-200 bg-white p-6 text-start shadow-xl dark:border-slate-700 dark:bg-slate-900"
          >
            <h2 class="text-lg font-bold text-slate-900 dark:text-slate-100">
              {{ 'CONTRACTS.LIST.CONFIRM_ACTIVATE.TITLE' | transloco: { id: target.id } }}
            </h2>
            <p class="text-sm text-slate-600 dark:text-slate-300">
              {{ 'CONTRACTS.LIST.CONFIRM_ACTIVATE.BODY' | transloco }}
            </p>
            <div class="flex flex-wrap justify-end gap-2 pt-2">
              <app-ui-button
                variant="outline"
                type="button"
                data-testid="activate-cancel-btn"
                [disabled]="busyContractId() === target.id"
                (clicked)="closeActivateConfirm()"
              >
                {{ 'CONTRACTS.LIST.CONFIRM_ACTIVATE.CANCEL' | transloco }}
              </app-ui-button>
              <app-ui-button
                variant="primary"
                type="button"
                data-testid="activate-confirm-btn"
                [disabled]="busyContractId() === target.id"
                (clicked)="confirmActivate()"
              >
                {{ 'CONTRACTS.LIST.CONFIRM_ACTIVATE.CONFIRM' | transloco }}
              </app-ui-button>
            </div>
          </div>
        </div>
      }
    </section>
  `,
})
export class MyContractsComponent implements OnInit {
  private readonly contractService = inject(ContractService);
  private readonly tokenStorage = inject(TokenStorageService);
  private readonly languageService = inject(LanguageService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly statuses = CONTRACT_STATUSES;
  protected readonly contracts = signal<ContractResponse[]>([]);
  protected readonly loading = signal(false);
  protected readonly busyContractId = signal<number | null>(null);
  protected readonly pendingActivation = signal<ContractResponse | null>(null);

  protected readonly statusFilter = signal<ContractStatus | ''>('');
  protected readonly currentPage = signal(0);
  protected readonly totalPages = signal(0);
  protected readonly totalElements = signal(0);

  protected readonly toastKey = signal<string | null>(null);
  protected readonly toastContractId = signal<number | null>(null);
  protected readonly errorKey = signal<string | null>(null);
  protected readonly errorDetail = signal<string | null>(null);

  protected readonly canActivate = computed(() => this.tokenStorage.hasRole('OWNER', 'AGENT'));
  protected readonly dateLocale = computed(() =>
    this.languageService.currentLang() === 'ar' ? 'ar' : 'en-US',
  );

  private activeListSub?: Subscription;

  constructor() {
    this.destroyRef.onDestroy(() => this.activeListSub?.unsubscribe());
  }

  ngOnInit(): void {
    this.loadContracts();
  }

  protected onStatusFilterChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as ContractStatus | '';
    this.statusFilter.set(value);
    this.currentPage.set(0);
    this.loadContracts();
  }

  protected resetFilters(): void {
    this.statusFilter.set('');
    this.currentPage.set(0);
    this.loadContracts();
  }

  protected goToPage(page: number): void {
    if (page < 0 || (this.totalPages() > 0 && page >= this.totalPages())) {
      return;
    }
    this.currentPage.set(page);
    this.loadContracts();
  }

  protected openActivateConfirm(contract: ContractResponse): void {
    this.errorKey.set(null);
    this.errorDetail.set(null);
    this.pendingActivation.set(contract);
  }

  protected closeActivateConfirm(): void {
    if (this.busyContractId() !== null) {
      return;
    }
    this.pendingActivation.set(null);
  }

  protected confirmActivate(): void {
    const target = this.pendingActivation();
    if (!target) {
      return;
    }
    this.busyContractId.set(target.id);
    this.errorKey.set(null);
    this.errorDetail.set(null);

    this.contractService.activate(target.id).subscribe({
      next: (updated) => {
        this.contracts.update((rows) => rows.map((row) => (row.id === updated.id ? updated : row)));
        this.busyContractId.set(null);
        this.pendingActivation.set(null);
        this.toastContractId.set(updated.id);
        this.toastKey.set('CONTRACTS.LIST.TOAST.ACTIVATED');
      },
      error: (err: HttpErrorResponse) => {
        this.busyContractId.set(null);
        this.pendingActivation.set(null);
        this.setError('CONTRACTS.LIST.ERRORS.ACTIVATE_FAILED', err);
      },
    });
  }

  protected dismissToast(): void {
    this.toastKey.set(null);
    this.toastContractId.set(null);
  }

  protected dismissError(): void {
    this.errorKey.set(null);
    this.errorDetail.set(null);
  }

  protected viewerRoleKey(contract: ContractResponse): string {
    const userId = this.tokenStorage.currentUserId();
    if (userId !== null && userId === contract.tenantId) {
      return 'CONTRACTS.LIST.ROLES.TENANT';
    }
    if (userId !== null && userId === contract.ownerId) {
      return 'CONTRACTS.LIST.ROLES.OWNER';
    }
    if (this.tokenStorage.hasRole('AGENT')) {
      return 'CONTRACTS.LIST.ROLES.AGENT';
    }
    if (this.tokenStorage.hasRole('ADMIN')) {
      return 'CONTRACTS.LIST.ROLES.ADMIN';
    }
    if (this.tokenStorage.hasRole('OWNER')) {
      return 'CONTRACTS.LIST.ROLES.OWNER';
    }
    return 'CONTRACTS.LIST.ROLES.TENANT';
  }

  protected formatMoney(amount: number, currency: string): string {
    const formatted = new Intl.NumberFormat(this.dateLocale(), {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }).format(amount);
    return `${formatted} ${currency}`;
  }

  protected statusBadgeClass(status: ContractStatus): string {
    switch (status) {
      case 'DRAFT':
        return 'border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/60 dark:text-amber-300';
      case 'ACTIVE':
        return 'border-emerald-200 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300';
      case 'COMPLETED':
        return 'border-sky-200 bg-sky-50 text-sky-800 dark:border-sky-800 dark:bg-sky-950/60 dark:text-sky-300';
      case 'TERMINATED':
        return 'border-rose-200 bg-rose-50 text-rose-800 dark:border-rose-800 dark:bg-rose-950/60 dark:text-rose-300';
    }
  }

  private loadContracts(): void {
    this.activeListSub?.unsubscribe();
    this.loading.set(true);
    this.errorKey.set(null);
    this.errorDetail.set(null);

    const status = this.statusFilter() || null;
    this.activeListSub = this.contractService
      .list({ status, page: this.currentPage(), size: PAGE_SIZE })
      .subscribe({
        next: (page) => {
          this.contracts.set(page.content);
          this.currentPage.set(page.page);
          this.totalPages.set(page.totalPages);
          this.totalElements.set(page.totalElements);
          this.loading.set(false);
        },
        error: (err: HttpErrorResponse) => {
          this.contracts.set([]);
          this.loading.set(false);
          this.setError('CONTRACTS.LIST.ERRORS.LOAD_FAILED', err);
        },
      });
  }

  private setError(fallbackKey: string, err: HttpErrorResponse): void {
    const problem = err.error as ProblemDetail | null | undefined;
    this.errorKey.set(fallbackKey);
    this.errorDetail.set(problem?.detail ?? problem?.title ?? null);
  }
}
