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
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subscription } from 'rxjs';
import { ProblemDetail } from '../../../core/api/models/problem-detail.model';
import { LanguageService } from '../../../core/services/language.service';
import { UiButtonComponent } from '../../../shared/components/ui-button/ui-button.component';
import { OfferSummary } from '../models/contract.model';
import { ContractService } from '../services/contract.service';

function todayIsoDate(): string {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

function parsePositiveInt(raw: string | null): number | null {
  if (!raw || !/^\d+$/.test(raw.trim())) {
    return null;
  }
  const num = Number(raw.trim());
  return Number.isInteger(num) && num >= 1 ? num : null;
}

function notInPastValidator(control: AbstractControl): ValidationErrors | null {
  const value = control.value as string | null;
  if (!value) {
    return null;
  }
  return value < todayIsoDate() ? { pastDate: true } : null;
}

function dateRangeValidator(group: AbstractControl): ValidationErrors | null {
  const start = group.get('startDate')?.value as string | null;
  const end = group.get('endDate')?.value as string | null;
  if (!start || !end) {
    return null;
  }
  return end > start ? null : { endNotAfterStart: true };
}

@Component({
  selector: 'app-create-contract-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink, TranslocoPipe, UiButtonComponent],
  template: `
    <section class="mx-auto max-w-3xl space-y-6 text-start">
      <div
        class="rounded-2xl border border-slate-200 bg-white ps-6 pe-6 py-6 shadow-2xs dark:border-slate-800 dark:bg-slate-900"
      >
        <h1 class="text-2xl font-extrabold tracking-tight text-slate-900 dark:text-slate-100">
          {{ 'CONTRACTS.CREATE.TITLE' | transloco }}
        </h1>
        <p class="mt-1 text-sm text-slate-600 dark:text-slate-400">
          {{ 'CONTRACTS.CREATE.SUBTITLE' | transloco }}
        </p>
      </div>

      @if (loadingOffer()) {
        <div
          data-testid="offer-loading"
          class="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400"
        >
          {{ 'CONTRACTS.CREATE.LOADING' | transloco }}
        </div>
      } @else if (unavailableKey()) {
        <div
          role="alert"
          data-testid="offer-unavailable"
          class="space-y-4 rounded-2xl border border-amber-200 bg-amber-50 p-6 dark:border-amber-800 dark:bg-amber-950/50"
        >
          <p class="text-sm font-semibold text-amber-900 dark:text-amber-200">
            {{ unavailableKey()! | transloco }}
          </p>
          <a
            routerLink="/offers"
            data-testid="back-to-offers-link"
            class="inline-flex items-center justify-center rounded-xl bg-emerald-600 ps-4 pe-4 py-2 text-xs font-semibold text-white transition hover:bg-emerald-700"
          >
            {{ 'CONTRACTS.CREATE.BACK_TO_OFFERS' | transloco }}
          </a>
        </div>
      } @else if (offer(); as accepted) {
        <div
          data-testid="offer-summary"
          class="space-y-3 rounded-2xl border border-slate-200 bg-white ps-6 pe-6 py-5 shadow-2xs dark:border-slate-800 dark:bg-slate-900"
        >
          <div class="flex flex-wrap items-center justify-between gap-2">
            <h2 class="text-base font-bold text-slate-900 dark:text-slate-100">
              {{ 'CONTRACTS.CREATE.SUMMARY_TITLE' | transloco }}
            </h2>
            <span
              class="inline-flex rounded-full border border-emerald-200 bg-emerald-50 ps-2.5 pe-2.5 py-0.5 text-xs font-semibold text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300"
            >
              {{ accepted.status }}
            </span>
          </div>

          <div class="grid grid-cols-1 gap-3 text-sm sm:grid-cols-2">
            <div>
              <span class="text-xs font-semibold text-slate-500 dark:text-slate-400">
                {{ 'CONTRACTS.CREATE.OFFER_ID' | transloco }}
              </span>
              <p class="font-bold text-slate-900 dark:text-slate-100">#{{ accepted.id }}</p>
            </div>
            <div>
              <span class="text-xs font-semibold text-slate-500 dark:text-slate-400">
                {{ 'CONTRACTS.CREATE.PROPERTY_ID' | transloco }}
              </span>
              <p class="font-bold text-slate-900 dark:text-slate-100">
                @if (accepted.locationName) {
                  {{ accepted.locationName }} (#{{ accepted.propertyId }})
                } @else {
                  #{{ accepted.propertyId }}
                }
              </p>
            </div>
            <div>
              <span class="text-xs font-semibold text-slate-500 dark:text-slate-400">
                {{ 'CONTRACTS.CREATE.TENANT_ID' | transloco }}
              </span>
              <p class="font-bold text-slate-900 dark:text-slate-100">#{{ accepted.buyerId }}</p>
            </div>
            <div>
              <span class="text-xs font-semibold text-slate-500 dark:text-slate-400">
                {{ 'CONTRACTS.CREATE.MONTHLY_RENT' | transloco }}
              </span>
              <p class="font-extrabold text-emerald-700 dark:text-emerald-300">
                {{ formatMoney(accepted.amount, accepted.currency) }}
              </p>
            </div>
          </div>
        </div>

        @if (errorKey()) {
          <div
            role="alert"
            data-testid="create-contract-error"
            class="rounded-xl border-s-4 border-rose-600 bg-rose-50 ps-4 pe-4 py-3 text-sm text-rose-800 dark:bg-rose-950/50 dark:text-rose-200"
          >
            <p class="font-medium">{{ errorKey()! | transloco }}</p>
            @if (errorDetail()) {
              <p class="mt-1 text-xs opacity-90">{{ errorDetail() }}</p>
            }
          </div>
        }

        <form
          [formGroup]="form"
          (ngSubmit)="onSubmit()"
          data-testid="create-contract-form"
          class="space-y-5 rounded-2xl border border-slate-200 bg-white ps-6 pe-6 py-6 shadow-2xs dark:border-slate-800 dark:bg-slate-900"
          novalidate
        >
          <div class="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label
                for="startDate"
                class="block text-xs font-semibold text-slate-700 dark:text-slate-300"
              >
                {{ 'CONTRACTS.CREATE.START_DATE' | transloco }}
              </label>
              <input
                id="startDate"
                type="date"
                formControlName="startDate"
                [min]="minStartDate"
                data-testid="start-date-input"
                class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-sm text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
              />
              @if (showStartError()) {
                <p
                  role="alert"
                  data-testid="start-date-error"
                  class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
                >
                  @if (form.controls.startDate.hasError('required')) {
                    {{ 'CONTRACTS.CREATE.ERRORS.START_REQUIRED' | transloco }}
                  } @else if (form.controls.startDate.hasError('pastDate')) {
                    {{ 'CONTRACTS.CREATE.ERRORS.START_PAST' | transloco }}
                  }
                </p>
              }
            </div>

            <div>
              <label
                for="endDate"
                class="block text-xs font-semibold text-slate-700 dark:text-slate-300"
              >
                {{ 'CONTRACTS.CREATE.END_DATE' | transloco }}
              </label>
              <input
                id="endDate"
                type="date"
                formControlName="endDate"
                [min]="form.controls.startDate.value || minStartDate"
                data-testid="end-date-input"
                class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-sm text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
              />
              @if (showEndError()) {
                <p
                  role="alert"
                  data-testid="end-date-error"
                  class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
                >
                  @if (form.controls.endDate.hasError('required')) {
                    {{ 'CONTRACTS.CREATE.ERRORS.END_REQUIRED' | transloco }}
                  } @else if (form.hasError('endNotAfterStart')) {
                    {{ 'CONTRACTS.CREATE.ERRORS.END_BEFORE_START' | transloco }}
                  }
                </p>
              }
            </div>
          </div>

          <div class="flex flex-wrap items-center justify-end gap-3 border-t border-slate-100 pt-4 dark:border-slate-800">
            <a
              routerLink="/offers"
              data-testid="cancel-create-contract"
              class="inline-flex items-center justify-center rounded-xl border border-slate-300 bg-white ps-4 pe-4 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              {{ 'CONTRACTS.CREATE.CANCEL' | transloco }}
            </a>
            <app-ui-button
              variant="primary"
              type="submit"
              data-testid="submit-contract-btn"
              [disabled]="submitting()"
            >
              {{
                (submitting() ? 'CONTRACTS.CREATE.SUBMITTING' : 'CONTRACTS.CREATE.SUBMIT')
                  | transloco
              }}
            </app-ui-button>
          </div>
        </form>
      }
    </section>
  `,
})
export class CreateContractFormComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly contractService = inject(ContractService);
  private readonly languageService = inject(LanguageService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly minStartDate = todayIsoDate();
  protected readonly loadingOffer = signal(true);
  protected readonly submitting = signal(false);
  protected readonly submitted = signal(false);
  protected readonly offer = signal<OfferSummary | null>(null);
  protected readonly unavailableKey = signal<string | null>(null);
  protected readonly errorKey = signal<string | null>(null);
  protected readonly errorDetail = signal<string | null>(null);

  protected readonly form = this.fb.group(
    {
      startDate: this.fb.control('', {
        nonNullable: true,
        validators: [Validators.required, notInPastValidator],
      }),
      endDate: this.fb.control('', {
        nonNullable: true,
        validators: [Validators.required],
      }),
    },
    { validators: [dateRangeValidator] },
  );

  protected readonly dateLocale = computed(() =>
    this.languageService.currentLang() === 'ar' ? 'ar' : 'en-US',
  );

  private querySub?: Subscription;
  private offerSub?: Subscription;

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.querySub?.unsubscribe();
      this.offerSub?.unsubscribe();
    });
  }

  ngOnInit(): void {
    this.querySub = this.route.queryParamMap.subscribe((params) => {
      const offerId = parsePositiveInt(params.get('offerId'));
      if (offerId === null) {
        this.loadingOffer.set(false);
        this.offer.set(null);
        this.unavailableKey.set('CONTRACTS.CREATE.OFFER_NOT_FOUND');
        return;
      }
      this.loadOffer(offerId);
    });
  }

  protected showStartError(): boolean {
    const ctrl = this.form.controls.startDate;
    return ctrl.invalid && (ctrl.touched || this.submitted());
  }

  protected showEndError(): boolean {
    const ctrl = this.form.controls.endDate;
    const interacted = ctrl.touched || this.submitted();
    return interacted && (ctrl.invalid || this.form.hasError('endNotAfterStart'));
  }

  protected formatMoney(amount: number, currency: string): string {
    const formatted = new Intl.NumberFormat(this.dateLocale(), {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }).format(amount);
    return `${formatted} ${currency}`;
  }

  protected onSubmit(): void {
    this.submitted.set(true);
    this.form.markAllAsTouched();
    const accepted = this.offer();
    if (!accepted || this.form.invalid || this.submitting()) {
      return;
    }

    this.submitting.set(true);
    this.errorKey.set(null);
    this.errorDetail.set(null);

    this.contractService
      .create({
        offerId: accepted.id,
        startDate: this.form.controls.startDate.value,
        endDate: this.form.controls.endDate.value,
      })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          void this.router.navigate(['/contracts']);
        },
        error: (err: HttpErrorResponse) => {
          this.submitting.set(false);
          const problem = err.error as ProblemDetail | null | undefined;
          this.errorKey.set('CONTRACTS.CREATE.ERRORS.SUBMIT_FAILED');
          this.errorDetail.set(problem?.detail ?? problem?.title ?? null);
        },
      });
  }

  private loadOffer(offerId: number): void {
    this.offerSub?.unsubscribe();
    this.loadingOffer.set(true);
    this.offer.set(null);
    this.unavailableKey.set(null);

    this.offerSub = this.contractService.getMyOffers().subscribe({
      next: (offers) => {
        const match = offers.find((item) => item.id === offerId) ?? null;
        this.loadingOffer.set(false);
        if (!match) {
          this.unavailableKey.set('CONTRACTS.CREATE.OFFER_NOT_FOUND');
          return;
        }
        if (match.status !== 'ACCEPTED') {
          this.unavailableKey.set('CONTRACTS.CREATE.OFFER_NOT_ACCEPTED');
          return;
        }
        this.offer.set(match);
      },
      error: () => {
        this.loadingOffer.set(false);
        this.unavailableKey.set('CONTRACTS.CREATE.ERRORS.LOAD_FAILED');
      },
    });
  }
}
