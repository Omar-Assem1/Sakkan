import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { ProblemDetail } from '../../../core/api/models/problem-detail.model';
import { UiButtonComponent } from '../../../shared/components/ui-button/ui-button.component';
import {
  CreateMaintenanceTicketRequest,
  MaintenanceTicketResponse,
  TICKET_CATEGORIES,
  TICKET_PRIORITIES,
  TicketCategory,
  TicketPriority,
} from '../models/maintenance.model';
import { MaintenanceService } from '../services/maintenance.service';

const TITLE_MAX_LENGTH = 150;
const DESCRIPTION_MAX_LENGTH = 2000;
const VISIT_TIME_MAX_LENGTH = 200;

function parsePositiveInteger(raw: unknown): number | null {
  if (raw === null || raw === undefined || raw === '') {
    return null;
  }
  const num = Number(raw);
  return Number.isInteger(num) && num >= 1 ? num : null;
}

function positiveIntegerValidator(control: AbstractControl): ValidationErrors | null {
  if (control.value === null || control.value === undefined || control.value === '') {
    return null;
  }
  return parsePositiveInteger(control.value) !== null ? null : { positiveInteger: true };
}

function nonBlankValidator(control: AbstractControl): ValidationErrors | null {
  if (typeof control.value !== 'string' || control.value.length === 0) {
    return null;
  }
  return control.value.trim().length > 0 ? null : { blank: true };
}

@Component({
  selector: 'app-submit-ticket-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink, TranslocoPipe, UiButtonComponent],
  template: `
    <section class="text-start" [class]="embedded() ? 'space-y-5' : 'mx-auto max-w-3xl space-y-6'">
      <div
        [class]="
          embedded()
            ? 'space-y-5'
            : 'rounded-2xl border border-slate-200 bg-white ps-6 pe-6 py-6 shadow-2xs transition-colors dark:border-slate-800 dark:bg-slate-900'
        "
      >
        @if (!embedded()) {
          <div class="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h1 class="text-2xl font-extrabold tracking-tight text-slate-900 dark:text-slate-100">
                {{ 'MAINTENANCE.FORM.TITLE' | transloco }}
              </h1>
              <p class="mt-1 text-sm text-slate-600 dark:text-slate-400">
                {{ 'MAINTENANCE.FORM.SUBTITLE' | transloco }}
              </p>
            </div>
            <a
              routerLink="/maintenance"
              data-testid="back-to-tickets-link"
              class="inline-flex items-center rounded-xl border border-slate-300 bg-white ps-3.5 pe-3.5 py-2 text-sm font-medium text-slate-700 shadow-2xs transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              {{ 'MAINTENANCE.FORM.BACK_TO_TICKETS' | transloco }}
            </a>
          </div>
        }

        @if (errorKey()) {
          <div
            role="alert"
            data-testid="submit-ticket-error"
            class="mt-4 flex items-start justify-between gap-3 rounded-xl border-s-4 border-rose-600 bg-rose-50 ps-4 pe-4 py-3 text-sm text-rose-800 dark:bg-rose-950/50 dark:text-rose-200"
          >
            <div class="space-y-1">
              <p class="font-medium">{{ errorKey()! | transloco }}</p>
              @if (errorDetail()) {
                <p class="text-xs opacity-90">{{ errorDetail() }}</p>
              }
            </div>
            <button
              type="button"
              data-testid="dismiss-error-btn"
              (click)="dismissError()"
              class="shrink-0 cursor-pointer rounded-md ps-2 pe-2 py-1 text-xs font-semibold text-rose-700 transition hover:bg-rose-100 dark:text-rose-200 dark:hover:bg-rose-900/60"
            >
              {{ 'MAINTENANCE.FORM.DISMISS' | transloco }}
            </button>
          </div>
        }

        @if (createdTicket(); as ticket) {
          <div
            role="status"
            data-testid="submit-ticket-success"
            class="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border-s-4 border-emerald-600 bg-emerald-50 ps-4 pe-4 py-3 text-sm font-medium text-emerald-800 dark:bg-emerald-950/50 dark:text-emerald-200"
          >
            <span>{{ 'MAINTENANCE.FORM.SUCCESS' | transloco: { id: ticket.id } }}</span>
            @if (!embedded()) {
              <a
                routerLink="/maintenance"
                data-testid="view-tickets-link"
                class="font-bold text-emerald-700 underline hover:text-emerald-800 dark:text-emerald-300"
              >
                {{ 'MAINTENANCE.FORM.VIEW_TICKETS' | transloco }}
              </a>
            }
          </div>
        }

        <form [formGroup]="form" (ngSubmit)="onSubmit()" class="mt-5 space-y-5" novalidate>
          @if (lockedPropertyId(); as lockedId) {
            <div class="flex items-center gap-2">
              <span
                data-testid="locked-property-badge"
                class="inline-flex items-center rounded-full border border-emerald-200 bg-emerald-50 ps-3.5 pe-3.5 py-1.5 text-xs font-semibold text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300"
              >
                {{ 'MAINTENANCE.FORM.PROPERTY_BADGE' | transloco: { id: lockedId } }}
              </span>
            </div>
          } @else {
            <div>
              <label
                for="ticketPropertyId"
                class="block text-sm font-semibold text-slate-700 dark:text-slate-300"
              >
                {{ 'MAINTENANCE.FORM.PROPERTY_ID_LABEL' | transloco }}
              </label>
              <input
                id="ticketPropertyId"
                type="number"
                min="1"
                step="1"
                formControlName="propertyId"
                data-testid="property-id-input"
                [placeholder]="'MAINTENANCE.FORM.PROPERTY_ID_PLACEHOLDER' | transloco"
                class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3.5 pe-3.5 py-2.5 text-sm text-slate-900 focus:border-emerald-600 focus:bg-white focus:ring-2 focus:ring-emerald-500/20 focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:bg-slate-800"
              />
              <p class="mt-1 text-xs text-slate-500 dark:text-slate-400">
                {{ 'MAINTENANCE.FORM.PROPERTY_ID_HINT' | transloco }}
              </p>
              @if (showError('propertyId')) {
                <p
                  data-testid="property-id-error"
                  class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
                >
                  {{
                    (form.controls.propertyId.hasError('required')
                      ? 'MAINTENANCE.FORM.VALIDATION.PROPERTY_ID_REQUIRED'
                      : 'MAINTENANCE.FORM.VALIDATION.PROPERTY_ID_POSITIVE') | transloco
                  }}
                </p>
              }
            </div>
          }

          <div class="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label
                for="ticketCategory"
                class="block text-sm font-semibold text-slate-700 dark:text-slate-300"
              >
                {{ 'MAINTENANCE.FORM.CATEGORY_LABEL' | transloco }}
              </label>
              <select
                id="ticketCategory"
                formControlName="category"
                data-testid="category-select"
                class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3.5 pe-3.5 py-2.5 text-sm text-slate-900 focus:border-emerald-600 focus:bg-white focus:ring-2 focus:ring-emerald-500/20 focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:bg-slate-800"
              >
                <option value="">{{ 'MAINTENANCE.FORM.CATEGORY_PLACEHOLDER' | transloco }}</option>
                @for (cat of categories; track cat) {
                  <option [value]="cat">{{ 'MAINTENANCE.CATEGORIES.' + cat | transloco }}</option>
                }
              </select>
              @if (showError('category')) {
                <p
                  data-testid="category-error"
                  class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
                >
                  {{ 'MAINTENANCE.FORM.VALIDATION.CATEGORY_REQUIRED' | transloco }}
                </p>
              }
            </div>

            <div>
              <label
                for="ticketPriority"
                class="block text-sm font-semibold text-slate-700 dark:text-slate-300"
              >
                {{ 'MAINTENANCE.FORM.PRIORITY_LABEL' | transloco }}
              </label>
              <select
                id="ticketPriority"
                formControlName="priority"
                data-testid="priority-select"
                class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3.5 pe-3.5 py-2.5 text-sm text-slate-900 focus:border-emerald-600 focus:bg-white focus:ring-2 focus:ring-emerald-500/20 focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:bg-slate-800"
              >
                @for (prio of priorities; track prio) {
                  <option [value]="prio">{{ 'MAINTENANCE.PRIORITIES.' + prio | transloco }}</option>
                }
              </select>
              @if (showError('priority')) {
                <p
                  data-testid="priority-error"
                  class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
                >
                  {{ 'MAINTENANCE.FORM.VALIDATION.PRIORITY_REQUIRED' | transloco }}
                </p>
              }
            </div>
          </div>

          <div>
            <div class="flex items-center justify-between gap-2">
              <label
                for="ticketTitle"
                class="block text-sm font-semibold text-slate-700 dark:text-slate-300"
              >
                {{ 'MAINTENANCE.FORM.TITLE_LABEL' | transloco }}
              </label>
              <span class="text-xs text-slate-500 dark:text-slate-400">
                {{ (form.controls.title.value ?? '').length }}/{{ titleMaxLength }}
              </span>
            </div>
            <input
              id="ticketTitle"
              type="text"
              formControlName="title"
              data-testid="title-input"
              [placeholder]="'MAINTENANCE.FORM.TITLE_PLACEHOLDER' | transloco"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3.5 pe-3.5 py-2.5 text-sm text-slate-900 focus:border-emerald-600 focus:bg-white focus:ring-2 focus:ring-emerald-500/20 focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:bg-slate-800"
            />
            @if (showError('title')) {
              <p
                data-testid="title-error"
                class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
              >
                {{
                  (form.controls.title.hasError('maxlength')
                    ? 'MAINTENANCE.FORM.VALIDATION.TITLE_MAXLENGTH'
                    : 'MAINTENANCE.FORM.VALIDATION.TITLE_REQUIRED') | transloco
                }}
              </p>
            }
          </div>

          <div>
            <div class="flex items-center justify-between gap-2">
              <label
                for="ticketDescription"
                class="block text-sm font-semibold text-slate-700 dark:text-slate-300"
              >
                {{ 'MAINTENANCE.FORM.DESCRIPTION_LABEL' | transloco }}
              </label>
              <span class="text-xs text-slate-500 dark:text-slate-400">
                {{ (form.controls.description.value ?? '').length }}/{{ descriptionMaxLength }}
              </span>
            </div>
            <textarea
              id="ticketDescription"
              rows="4"
              formControlName="description"
              data-testid="description-input"
              [placeholder]="'MAINTENANCE.FORM.DESCRIPTION_PLACEHOLDER' | transloco"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3.5 pe-3.5 py-2.5 text-sm text-slate-900 focus:border-emerald-600 focus:bg-white focus:ring-2 focus:ring-emerald-500/20 focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:bg-slate-800"
            ></textarea>
            @if (showError('description')) {
              <p
                data-testid="description-error"
                class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
              >
                {{
                  (form.controls.description.hasError('maxlength')
                    ? 'MAINTENANCE.FORM.VALIDATION.DESCRIPTION_MAXLENGTH'
                    : 'MAINTENANCE.FORM.VALIDATION.DESCRIPTION_REQUIRED') | transloco
                }}
              </p>
            }
          </div>

          <div>
            <div class="flex items-center justify-between gap-2">
              <label
                for="ticketVisitTime"
                class="block text-sm font-semibold text-slate-700 dark:text-slate-300"
              >
                {{ 'MAINTENANCE.FORM.PREFERRED_VISIT_TIME_LABEL' | transloco }}
              </label>
              <span class="text-xs text-slate-500 dark:text-slate-400">
                {{ (form.controls.preferredVisitTime.value ?? '').length }}/{{ visitTimeMaxLength }}
              </span>
            </div>
            <input
              id="ticketVisitTime"
              type="text"
              formControlName="preferredVisitTime"
              data-testid="visit-time-input"
              [placeholder]="'MAINTENANCE.FORM.PREFERRED_VISIT_TIME_PLACEHOLDER' | transloco"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3.5 pe-3.5 py-2.5 text-sm text-slate-900 focus:border-emerald-600 focus:bg-white focus:ring-2 focus:ring-emerald-500/20 focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:focus:bg-slate-800"
            />
            @if (showError('preferredVisitTime')) {
              <p
                data-testid="visit-time-error"
                class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
              >
                {{ 'MAINTENANCE.FORM.VALIDATION.VISIT_TIME_MAXLENGTH' | transloco }}
              </p>
            }
          </div>

          <div class="flex flex-wrap items-center justify-end gap-3 pt-2">
            @if (embedded()) {
              <app-ui-button
                variant="outline"
                type="button"
                data-testid="cancel-btn"
                [disabled]="submitting()"
                (clicked)="onCancel()"
              >
                {{ 'MAINTENANCE.FORM.CANCEL' | transloco }}
              </app-ui-button>
            }
            <app-ui-button
              variant="primary"
              type="submit"
              data-testid="submit-ticket-btn"
              [disabled]="submitting()"
            >
              {{
                (submitting() ? 'MAINTENANCE.FORM.SUBMITTING' : 'MAINTENANCE.FORM.SUBMIT')
                  | transloco
              }}
            </app-ui-button>
          </div>
        </form>
      </div>
    </section>
  `,
})
export class SubmitTicketFormComponent {
  private readonly fb = inject(FormBuilder);
  private readonly maintenanceService = inject(MaintenanceService);
  private readonly route = inject(ActivatedRoute, { optional: true });

  readonly propertyIdInput = input<number | null>(null);
  readonly embedded = input<boolean>(false);
  readonly ticketCreated = output<MaintenanceTicketResponse>();
  readonly cancelled = output<void>();

  protected readonly categories = TICKET_CATEGORIES;
  protected readonly priorities = TICKET_PRIORITIES;
  protected readonly titleMaxLength = TITLE_MAX_LENGTH;
  protected readonly descriptionMaxLength = DESCRIPTION_MAX_LENGTH;
  protected readonly visitTimeMaxLength = VISIT_TIME_MAX_LENGTH;

  private readonly routePropertyId = parsePositiveInteger(
    this.route?.snapshot?.paramMap?.get('propertyId') ??
      this.route?.snapshot?.queryParamMap?.get('propertyId'),
  );

  // Embedded input takes precedence over route/query params when locking propertyId.
  protected readonly lockedPropertyId = computed(
    () => parsePositiveInteger(this.propertyIdInput()) ?? this.routePropertyId,
  );

  protected readonly submitting = signal(false);
  protected readonly submitted = signal(false);
  protected readonly createdTicket = signal<MaintenanceTicketResponse | null>(null);
  protected readonly errorKey = signal<string | null>(null);
  protected readonly errorDetail = signal<string | null>(null);

  protected readonly form = this.fb.group({
    propertyId: [null as number | null, [Validators.required, positiveIntegerValidator]],
    category: ['' as TicketCategory | '', [Validators.required]],
    priority: ['MEDIUM' as TicketPriority, [Validators.required]],
    title: ['', [Validators.required, nonBlankValidator, Validators.maxLength(TITLE_MAX_LENGTH)]],
    description: [
      '',
      [Validators.required, nonBlankValidator, Validators.maxLength(DESCRIPTION_MAX_LENGTH)],
    ],
    preferredVisitTime: ['', [Validators.maxLength(VISIT_TIME_MAX_LENGTH)]],
  });

  constructor() {
    effect(() => {
      const locked = this.lockedPropertyId();
      if (locked !== null) {
        this.form.controls.propertyId.setValue(locked);
      }
    });
  }

  protected showError(
    controlName: 'propertyId' | 'category' | 'priority' | 'title' | 'description' | 'preferredVisitTime',
  ): boolean {
    const control = this.form.controls[controlName];
    return control.invalid && (control.touched || this.submitted());
  }

  protected dismissError(): void {
    this.errorKey.set(null);
    this.errorDetail.set(null);
  }

  protected onCancel(): void {
    this.cancelled.emit();
  }

  protected onSubmit(): void {
    this.submitted.set(true);
    this.dismissError();

    const locked = this.lockedPropertyId();
    if (locked !== null) {
      this.form.controls.propertyId.setValue(locked);
    }

    if (this.form.invalid || this.submitting()) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();
    const propertyId = parsePositiveInteger(raw.propertyId);
    if (propertyId === null || !raw.category) {
      this.form.markAllAsTouched();
      return;
    }

    const trimmedVisitTime = (raw.preferredVisitTime ?? '').trim();
    const payload: CreateMaintenanceTicketRequest = {
      propertyId,
      category: raw.category,
      priority: raw.priority ?? 'MEDIUM',
      title: (raw.title ?? '').trim(),
      description: (raw.description ?? '').trim(),
      preferredVisitTime: trimmedVisitTime.length > 0 ? trimmedVisitTime : null,
    };

    this.submitting.set(true);
    this.createdTicket.set(null);

    this.maintenanceService.createTicket(payload).subscribe({
      next: (ticket) => {
        this.submitting.set(false);
        this.createdTicket.set(ticket);
        this.submitted.set(false);
        this.form.reset({
          propertyId: this.lockedPropertyId(),
          category: '',
          priority: 'MEDIUM',
          title: '',
          description: '',
          preferredVisitTime: '',
        });
        this.ticketCreated.emit(ticket);
      },
      error: (err: HttpErrorResponse) => {
        this.submitting.set(false);
        this.applyHttpError(err);
      },
    });
  }

  private applyHttpError(err: HttpErrorResponse): void {
    const problem =
      err.error && typeof err.error === 'object' ? (err.error as Partial<ProblemDetail>) : null;
    const detail =
      typeof problem?.detail === 'string' && problem.detail.trim().length > 0
        ? problem.detail.trim()
        : null;

    if (err.status === 403) {
      this.errorKey.set('MAINTENANCE.ERRORS.NO_ACTIVE_CONTRACT');
      this.errorDetail.set(detail);
      return;
    }
    if (err.status === 400) {
      this.errorKey.set('MAINTENANCE.ERRORS.VALIDATION_400');
      const fieldSummary =
        !detail && problem?.errors && typeof problem.errors === 'object'
          ? Object.values(problem.errors).join(' ')
          : null;
      this.errorDetail.set(detail ?? fieldSummary);
      return;
    }
    if (err.status === 401) {
      this.errorKey.set('MAINTENANCE.ERRORS.UNAUTHORIZED_401');
      this.errorDetail.set(null);
      return;
    }
    this.errorKey.set('MAINTENANCE.ERRORS.GENERIC');
    this.errorDetail.set(null);
  }
}
