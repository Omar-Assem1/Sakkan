import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DOCUMENT,
  DestroyRef,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { LanguageService } from '../../../core/services/language.service';
import { UiButtonComponent } from '../../../shared/components/ui-button/ui-button.component';
import {
  MaintenanceTicketHistoryResponse,
  MaintenanceTicketResponse,
  TicketStatus,
} from '../models/maintenance.model';
import { MaintenanceService } from '../services/maintenance.service';

@Component({
  selector: 'app-ticket-history-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, TranslocoPipe, UiButtonComponent],
  template: `
    <div
      data-testid="history-panel-backdrop"
      (click)="onBackdropClick($event)"
      class="fixed inset-0 z-[60] bg-slate-950/60 backdrop-blur-xs"
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="ticket-history-title"
        data-testid="history-panel-dialog"
        class="fixed inset-y-0 end-0 flex h-full w-full max-w-lg flex-col border-s border-slate-200 bg-white text-start shadow-2xl dark:border-slate-800 dark:bg-slate-900"
      >
        <div class="flex items-start justify-between gap-3 border-b border-slate-200 ps-6 pe-6 py-5 dark:border-slate-800">
          <div class="min-w-0 flex-1">
            <h2
              id="ticket-history-title"
              class="text-lg font-bold text-slate-900 dark:text-slate-100"
            >
              {{ 'MAINTENANCE.HISTORY.TITLE' | transloco }}
            </h2>
            <p class="mt-0.5 text-xs font-medium text-slate-500 dark:text-slate-400">
              {{ 'MAINTENANCE.HISTORY.SUBTITLE' | transloco: { id: ticket().id } }}
            </p>
            <div class="mt-2.5 flex flex-wrap items-center gap-2">
              <span class="truncate text-sm font-semibold text-slate-800 dark:text-slate-200">
                {{ ticket().title }}
              </span>
              <span
                class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                [class]="statusBadgeClass(ticket().status)"
              >
                {{ 'MAINTENANCE.STATUSES.' + ticket().status | transloco }}
              </span>
            </div>
          </div>

          <button
            type="button"
            data-testid="history-close-btn"
            [attr.aria-label]="'MAINTENANCE.HISTORY.CLOSE' | transloco"
            (click)="closed.emit()"
            class="shrink-0 cursor-pointer rounded-lg ps-2.5 pe-2.5 py-1.5 text-sm font-semibold text-slate-500 transition hover:bg-slate-100 hover:text-slate-800 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-slate-100"
          >
            ✕
          </button>
        </div>

        <div class="flex-1 overflow-y-auto ps-6 pe-6 py-5">
          @if (loading()) {
            <p
              data-testid="history-loading"
              class="py-8 text-center text-sm text-slate-500 dark:text-slate-400"
            >
              {{ 'MAINTENANCE.HISTORY.LOADING' | transloco }}
            </p>
          } @else if (errorKey(); as errKey) {
            <div
              role="alert"
              data-testid="history-error"
              class="space-y-4 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800 dark:border-rose-800/80 dark:bg-rose-950/60 dark:text-rose-200"
            >
              <p class="font-semibold">{{ errKey | transloco }}</p>
              <div>
                <app-ui-button
                  variant="outline"
                  type="button"
                  data-testid="history-retry-btn"
                  (clicked)="retry()"
                >
                  {{ 'MAINTENANCE.HISTORY.RETRY' | transloco }}
                </app-ui-button>
              </div>
            </div>
          } @else if (entries().length === 0) {
            <div
              data-testid="history-empty"
              class="rounded-xl border border-dashed border-slate-300 p-8 text-center text-sm text-slate-500 dark:border-slate-700 dark:text-slate-400"
            >
              {{ 'MAINTENANCE.HISTORY.EMPTY' | transloco }}
            </div>
          } @else {
            <ol class="relative ms-2 space-y-5 border-s-2 border-slate-200 ps-5 dark:border-slate-700">
              @for (entry of entries(); track entry.id) {
                <li
                  [attr.data-testid]="'history-entry-' + entry.id"
                  class="relative rounded-xl border border-slate-200 bg-slate-50/70 p-4 dark:border-slate-800 dark:bg-slate-800/50"
                >
                  <span
                    aria-hidden="true"
                    class="absolute -start-[27px] top-4 h-3 w-3 rounded-full border-2 border-white dark:border-slate-900"
                    [class]="timelineDotClass(entry.newStatus)"
                  ></span>

                  <div class="flex flex-wrap items-center gap-1.5">
                    @if (entry.previousStatus === null) {
                      <span
                        class="inline-flex rounded-full border border-slate-300 bg-slate-100 ps-2.5 pe-2.5 py-0.5 text-xs font-semibold text-slate-700 dark:border-slate-600 dark:bg-slate-700 dark:text-slate-200"
                      >
                        {{ 'MAINTENANCE.HISTORY.CREATED' | transloco }}
                      </span>
                      <span aria-hidden="true" class="text-xs font-bold text-slate-400 dark:text-slate-500">
                        {{ 'MAINTENANCE.HISTORY.ARROW' | transloco }}
                      </span>
                      <span
                        class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                        [class]="statusBadgeClass(entry.newStatus)"
                      >
                        {{ 'MAINTENANCE.STATUSES.' + entry.newStatus | transloco }}
                      </span>
                    } @else if (isReassignment(entry)) {
                      <span
                        class="inline-flex rounded-full border border-violet-200 bg-violet-50 ps-2.5 pe-2.5 py-0.5 text-xs font-semibold text-violet-800 dark:border-violet-800 dark:bg-violet-950/60 dark:text-violet-300"
                      >
                        {{ 'MAINTENANCE.HISTORY.REASSIGNED' | transloco }}
                      </span>
                      <span
                        class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                        [class]="statusBadgeClass(entry.newStatus)"
                      >
                        {{ 'MAINTENANCE.STATUSES.' + entry.newStatus | transloco }}
                      </span>
                    } @else {
                      <span
                        class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                        [class]="statusBadgeClass(entry.previousStatus)"
                      >
                        {{ 'MAINTENANCE.STATUSES.' + entry.previousStatus | transloco }}
                      </span>
                      <span aria-hidden="true" class="text-xs font-bold text-slate-400 dark:text-slate-500">
                        {{ 'MAINTENANCE.HISTORY.ARROW' | transloco }}
                      </span>
                      <span
                        class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                        [class]="statusBadgeClass(entry.newStatus)"
                      >
                        {{ 'MAINTENANCE.STATUSES.' + entry.newStatus | transloco }}
                      </span>
                    }
                  </div>

                  <dl class="mt-2.5 space-y-1 text-xs text-slate-600 dark:text-slate-300">
                    @if (entry.assignedStaffId !== null) {
                      <div class="flex flex-wrap gap-1">
                        <dt class="text-slate-500 dark:text-slate-400">
                          {{ 'MAINTENANCE.HISTORY.ASSIGNED_STAFF_LABEL' | transloco }}:
                        </dt>
                        <dd class="font-semibold text-slate-800 dark:text-slate-100">
                          {{ resolveStaffName(entry.assignedStaffId) }}
                        </dd>
                      </div>
                    }
                    <div class="flex flex-wrap gap-1">
                      <dt class="text-slate-500 dark:text-slate-400">
                        {{ 'MAINTENANCE.HISTORY.CHANGED_BY_LABEL' | transloco }}:
                      </dt>
                      <dd class="font-semibold text-slate-800 dark:text-slate-100">
                        {{ entry.changedBy }}
                      </dd>
                    </div>
                  </dl>

                  <time class="mt-2 block text-[11px] text-slate-400 dark:text-slate-500">
                    {{ entry.occurredAt | date: 'medium' : undefined : dateLocale() }}
                  </time>
                </li>
              }
            </ol>
          }
        </div>
      </div>
    </div>
  `,
})
export class TicketHistoryPanelComponent {
  readonly ticket = input.required<MaintenanceTicketResponse>();
  readonly staffNameById = input<Record<number, string>>({});
  readonly refreshVersion = input<number>(0);
  readonly closed = output<void>();

  private readonly maintenanceService = inject(MaintenanceService);
  private readonly languageService = inject(LanguageService);
  private readonly document = inject(DOCUMENT);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly entries = signal<MaintenanceTicketHistoryResponse[]>([]);
  protected readonly loading = signal(false);
  protected readonly errorKey = signal<string | null>(null);
  protected readonly dateLocale = computed(() =>
    this.languageService.currentLang() === 'ar' ? 'ar' : 'en-US',
  );
  private readonly retryCount = signal(0);

  constructor() {
    // Capture-phase listener intercepts Escape before bubble-phase document listeners
    // on parent property modals so closing this panel does not dismiss the outer dialog.
    const onKeydown = (event: KeyboardEvent): void => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        event.stopImmediatePropagation();
        this.closed.emit();
      }
    };
    this.document.addEventListener('keydown', onKeydown, { capture: true });
    this.destroyRef.onDestroy(() => {
      this.document.removeEventListener('keydown', onKeydown, { capture: true });
    });

    // Re-fetch when the selected ticket changes, parent increments refreshVersion after a mutation, or Retry is clicked.
    effect((onCleanup) => {
      const ticketId = this.ticket().id;
      this.refreshVersion();
      this.retryCount();

      this.loading.set(true);
      this.errorKey.set(null);

      const sub = this.maintenanceService.getTicketHistory(ticketId).subscribe({
        next: (history) => {
          this.entries.set(history);
          this.loading.set(false);
        },
        error: (err: HttpErrorResponse) => {
          this.entries.set([]);
          this.loading.set(false);
          this.errorKey.set(this.mapErrorKey(err.status));
        },
      });

      onCleanup(() => sub.unsubscribe());
    });
  }

  protected retry(): void {
    this.retryCount.update((count) => count + 1);
  }

  protected onBackdropClick(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.closed.emit();
    }
  }

  protected isReassignment(entry: MaintenanceTicketHistoryResponse): boolean {
    return entry.previousStatus === 'ASSIGNED' && entry.newStatus === 'ASSIGNED';
  }

  protected resolveStaffName(staffId: number): string {
    return this.staffNameById()[staffId] ?? `#${staffId}`;
  }

  protected statusBadgeClass(status: TicketStatus): string {
    switch (status) {
      case 'OPEN':
        return 'border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/60 dark:text-amber-300';
      case 'ASSIGNED':
        return 'border-sky-200 bg-sky-50 text-sky-800 dark:border-sky-800 dark:bg-sky-950/60 dark:text-sky-300';
      case 'IN_PROGRESS':
        return 'border-indigo-200 bg-indigo-50 text-indigo-800 dark:border-indigo-800 dark:bg-indigo-950/60 dark:text-indigo-300';
      case 'RESOLVED':
        return 'border-emerald-200 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300';
    }
  }

  protected timelineDotClass(status: TicketStatus): string {
    switch (status) {
      case 'OPEN':
        return 'bg-amber-500';
      case 'ASSIGNED':
        return 'bg-sky-500';
      case 'IN_PROGRESS':
        return 'bg-indigo-500';
      case 'RESOLVED':
        return 'bg-emerald-500';
    }
  }

  private mapErrorKey(status: number): string {
    if (status === 403) {
      return 'MAINTENANCE.HISTORY.ERRORS.FORBIDDEN_403';
    }
    if (status === 404) {
      return 'MAINTENANCE.HISTORY.ERRORS.NOT_FOUND_404';
    }
    return 'MAINTENANCE.HISTORY.ERRORS.GENERIC';
  }
}
