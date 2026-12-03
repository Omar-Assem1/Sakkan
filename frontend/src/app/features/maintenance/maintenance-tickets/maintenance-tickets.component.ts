import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { Subscription } from 'rxjs';
import { ProblemDetail } from '../../../core/api/models/problem-detail.model';
import { LanguageService } from '../../../core/services/language.service';
import { TokenStorageService } from '../../../core/services/token-storage.service';
import { UiButtonComponent } from '../../../shared/components/ui-button/ui-button.component';
import {
  MAINTENANCE_TICKET_SORT_BY,
  MaintenanceStaffOptionResponse,
  MaintenanceTicketQuery,
  MaintenanceTicketResponse,
  MaintenanceTicketSortBy,
  SORT_DIRECTIONS,
  SortDirection,
  TICKET_CATEGORIES,
  TICKET_PRIORITIES,
  TICKET_STATUSES,
  TicketCategory,
  TicketPriority,
  TicketStatus,
} from '../models/maintenance.model';
import { MaintenanceService } from '../services/maintenance.service';
import { TicketHistoryPanelComponent } from '../ticket-history-panel/ticket-history-panel.component';

const PAGE_SIZE = 10;

function parsePositiveInt(raw: unknown): number | null {
  if (raw === null || raw === undefined || raw === '') {
    return null;
  }
  if (typeof raw === 'string' && !/^\d+$/.test(raw.trim())) {
    return null;
  }
  const num = Number(raw);
  return Number.isInteger(num) && num >= 1 ? num : null;
}

@Component({
  selector: 'app-maintenance-tickets',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, TranslocoPipe, UiButtonComponent, TicketHistoryPanelComponent],
  template: `
    <section
      class="text-start"
      [class]="embedded() ? 'space-y-4' : 'mx-auto max-w-6xl space-y-6'"
    >
      <div
        [class]="
          embedded()
            ? 'flex flex-wrap items-center justify-between gap-3'
            : 'flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white ps-6 pe-6 py-6 shadow-2xs transition-colors sm:flex-row sm:items-center sm:justify-between dark:border-slate-800 dark:bg-slate-900'
        "
      >
        @if (!embedded()) {
          <div>
            <h1 class="text-2xl font-extrabold tracking-tight text-slate-900 dark:text-slate-100">
              {{ 'MAINTENANCE.LIST.TITLE' | transloco }}
            </h1>
            <p class="mt-1 text-sm text-slate-600 dark:text-slate-400">
              {{ subtitleKey() | transloco }}
            </p>
          </div>
        } @else if (lockedPropertyId(); as lockedId) {
          <span
            data-testid="embedded-property-badge"
            class="inline-flex items-center rounded-full border border-emerald-200 bg-emerald-50 ps-3.5 pe-3.5 py-1 text-xs font-semibold text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300"
          >
            {{ 'MAINTENANCE.LIST.PROPERTY_SCOPED_BADGE' | transloco: { id: lockedId } }}
          </span>
        }

        @if (canSubmitTicket()) {
          @if (embedded()) {
            <app-ui-button
              variant="primary"
              type="button"
              data-testid="embedded-new-ticket-btn"
              (clicked)="requestNewTicket.emit()"
            >
              {{ 'MAINTENANCE.PROPERTY_ENTRY.REPORT_ISSUE' | transloco }}
            </app-ui-button>
          } @else {
            <a
              routerLink="/maintenance/new"
              data-testid="new-ticket-link"
              class="inline-flex items-center justify-center rounded-xl bg-emerald-600 ps-4 pe-4 py-2 text-sm font-semibold text-white shadow-2xs transition hover:bg-emerald-700 dark:hover:bg-emerald-500"
            >
              {{ 'MAINTENANCE.PROPERTY_ENTRY.REPORT_ISSUE' | transloco }}
            </a>
          }
        }
      </div>

      @if (toastKey()) {
        <div
          role="status"
          data-testid="tickets-toast"
          class="flex items-center justify-between gap-3 rounded-xl border-s-4 border-emerald-600 bg-emerald-50 ps-4 pe-4 py-3 text-sm font-medium text-emerald-800 dark:bg-emerald-950/50 dark:text-emerald-200"
        >
          <span>{{ toastKey()! | transloco: { id: toastTicketId() } }}</span>
          <button
            type="button"
            data-testid="tickets-toast-dismiss"
            (click)="dismissToast()"
            class="shrink-0 cursor-pointer rounded-md ps-2 pe-2 py-1 text-xs font-semibold text-emerald-700 transition hover:bg-emerald-100 dark:text-emerald-200 dark:hover:bg-emerald-900/60"
          >
            {{ 'MAINTENANCE.LIST.ACTIONS.DISMISS' | transloco }}
          </button>
        </div>
      }

      @if (errorKey()) {
        <div
          role="alert"
          data-testid="tickets-error"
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
            data-testid="tickets-error-dismiss"
            (click)="dismissError()"
            class="shrink-0 cursor-pointer rounded-md ps-2 pe-2 py-1 text-xs font-semibold text-rose-700 transition hover:bg-rose-100 dark:text-rose-200 dark:hover:bg-rose-900/60"
          >
            {{ 'MAINTENANCE.LIST.ACTIONS.DISMISS' | transloco }}
          </button>
        </div>
      }

      @if (canAssign() && staffLoadFailed()) {
        <div
          role="alert"
          data-testid="staff-load-warning"
          class="rounded-xl border border-amber-200 bg-amber-50 ps-4 pe-4 py-2.5 text-xs font-medium text-amber-800 dark:border-amber-800 dark:bg-amber-950/50 dark:text-amber-200"
        >
          {{ 'MAINTENANCE.LIST.STAFF_LOAD_FAILED' | transloco }}
        </div>
      } @else if (canAssign() && staffLoaded() && availableStaff().length === 0) {
        <div
          data-testid="no-staff-hint"
          class="rounded-xl border border-amber-200 bg-amber-50 ps-4 pe-4 py-2.5 text-xs font-medium text-amber-800 dark:border-amber-800 dark:bg-amber-950/50 dark:text-amber-200"
        >
          {{ 'MAINTENANCE.LIST.NO_STAFF_AVAILABLE' | transloco }}
        </div>
      }

      <div
        class="rounded-2xl border border-slate-200 bg-white ps-5 pe-5 py-5 shadow-2xs transition-colors dark:border-slate-800 dark:bg-slate-900"
      >
        <div class="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6">
          @if (!embedded()) {
            <div>
              <label
                for="filterPropertyId"
                class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
              >
                {{ 'MAINTENANCE.LIST.FILTERS.PROPERTY_ID' | transloco }}
              </label>
              <input
                id="filterPropertyId"
                type="number"
                min="1"
                step="1"
                data-testid="filter-property-id"
                [value]="propertyIdFilter()"
                (change)="onPropertyIdFilterChange($event)"
                [placeholder]="'MAINTENANCE.LIST.FILTERS.PROPERTY_ID_PLACEHOLDER' | transloco"
                class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
              />
              @if (propertyIdFilterError()) {
                <p
                  role="alert"
                  data-testid="filter-property-id-error"
                  class="mt-1 text-xs font-medium text-rose-700 dark:text-rose-300"
                >
                  {{ 'MAINTENANCE.LIST.FILTERS.INVALID_PROPERTY_ID' | transloco }}
                </p>
              }
            </div>
          }

          <div>
            <label
              for="filterStatus"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'MAINTENANCE.LIST.FILTERS.STATUS' | transloco }}
            </label>
            <select
              id="filterStatus"
              data-testid="filter-status"
              [value]="statusFilter()"
              (change)="onStatusFilterChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              <option value="">{{ 'MAINTENANCE.LIST.FILTERS.STATUS_ALL' | transloco }}</option>
              @for (s of statuses; track s) {
                <option [value]="s">{{ 'MAINTENANCE.STATUSES.' + s | transloco }}</option>
              }
            </select>
          </div>

          <div>
            <label
              for="filterPriority"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'MAINTENANCE.LIST.FILTERS.PRIORITY' | transloco }}
            </label>
            <select
              id="filterPriority"
              data-testid="filter-priority"
              [value]="priorityFilter()"
              (change)="onPriorityFilterChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              <option value="">{{ 'MAINTENANCE.LIST.FILTERS.PRIORITY_ALL' | transloco }}</option>
              @for (p of priorities; track p) {
                <option [value]="p">{{ 'MAINTENANCE.PRIORITIES.' + p | transloco }}</option>
              }
            </select>
          </div>

          <div>
            <label
              for="filterCategory"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'MAINTENANCE.LIST.FILTERS.CATEGORY' | transloco }}
            </label>
            <select
              id="filterCategory"
              data-testid="filter-category"
              [value]="categoryFilter()"
              (change)="onCategoryFilterChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              <option value="">{{ 'MAINTENANCE.LIST.FILTERS.CATEGORY_ALL' | transloco }}</option>
              @for (c of categories; track c) {
                <option [value]="c">{{ 'MAINTENANCE.CATEGORIES.' + c | transloco }}</option>
              }
            </select>
          </div>

          <div>
            <label
              for="sortBy"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'MAINTENANCE.LIST.FILTERS.SORT_BY' | transloco }}
            </label>
            <select
              id="sortBy"
              data-testid="sort-by"
              [value]="sortBy()"
              (change)="onSortByChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              @for (option of sortByOptions; track option) {
                <option [value]="option">{{ 'MAINTENANCE.SORT.' + option | transloco }}</option>
              }
            </select>
          </div>

          <div>
            <label
              for="sortDir"
              class="block text-xs font-semibold text-slate-600 dark:text-slate-400"
            >
              {{ 'MAINTENANCE.LIST.FILTERS.SORT_DIR' | transloco }}
            </label>
            <select
              id="sortDir"
              data-testid="sort-dir"
              [value]="sortDir()"
              (change)="onSortDirChange($event)"
              class="mt-1 block w-full rounded-xl border border-slate-300 bg-slate-50/50 ps-3 pe-3 py-2 text-xs text-slate-900 focus:border-emerald-600 focus:bg-white focus:outline-hidden dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              @for (dir of sortDirOptions; track dir) {
                <option [value]="dir">{{ 'MAINTENANCE.SORT.' + dir | transloco }}</option>
              }
            </select>
          </div>
        </div>

        <div class="mt-3 flex justify-end">
          <button
            type="button"
            data-testid="reset-filters-btn"
            (click)="resetFilters()"
            class="cursor-pointer rounded-lg border border-slate-300 bg-white ps-3 pe-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            {{ 'MAINTENANCE.LIST.FILTERS.RESET' | transloco }}
          </button>
        </div>

        @if (loading()) {
          <p data-testid="tickets-loading" class="mt-6 text-center text-sm text-slate-500 dark:text-slate-400">
            {{ 'MAINTENANCE.LIST.LOADING' | transloco }}
          </p>
        } @else if (tickets().length === 0) {
          <div
            data-testid="tickets-empty"
            class="mt-6 rounded-xl border border-dashed border-slate-300 p-8 text-center dark:border-slate-700"
          >
            <p class="text-base font-bold text-slate-900 dark:text-slate-100">
              {{ 'MAINTENANCE.LIST.EMPTY_TITLE' | transloco }}
            </p>
            <p class="mt-1 text-sm text-slate-500 dark:text-slate-400">
              {{ 'MAINTENANCE.LIST.EMPTY_DESCRIPTION' | transloco }}
            </p>
          </div>
        } @else {
          <div class="mt-6 space-y-3" data-testid="tickets-list">
            @for (ticket of tickets(); track ticket.id) {
              <article
                [attr.data-testid]="'ticket-row-' + ticket.id"
                class="rounded-xl border border-slate-200 bg-slate-50/50 p-4 transition hover:bg-slate-50 dark:border-slate-800 dark:bg-slate-800/40 dark:hover:bg-slate-800/70"
              >
                <div class="flex flex-col gap-4 lg:flex-row lg:items-start lg:justify-between">
                  <div class="min-w-0 flex-1 space-y-2">
                    <div class="flex flex-wrap items-center gap-2">
                      <span
                        class="rounded bg-slate-200/80 ps-2 pe-2 py-0.5 text-xs font-bold text-slate-700 dark:bg-slate-700 dark:text-slate-200"
                      >
                        #{{ ticket.id }}
                      </span>
                      <span
                        class="rounded bg-slate-100 ps-2 pe-2 py-0.5 text-xs font-semibold text-slate-600 dark:bg-slate-800 dark:text-slate-300"
                      >
                        {{ 'MAINTENANCE.LIST.COLUMNS.PROPERTY' | transloco }} #{{ ticket.propertyId }}
                      </span>
                      <span
                        class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                        [class]="statusBadgeClass(ticket.status)"
                        [attr.data-testid]="'ticket-status-' + ticket.id"
                      >
                        {{ 'MAINTENANCE.STATUSES.' + ticket.status | transloco }}
                      </span>
                      <span
                        class="inline-flex rounded-full border ps-2.5 pe-2.5 py-0.5 text-xs font-semibold"
                        [class]="priorityBadgeClass(ticket.priority)"
                        [attr.data-testid]="'ticket-priority-' + ticket.id"
                      >
                        {{ 'MAINTENANCE.PRIORITIES.' + ticket.priority | transloco }}
                      </span>
                      <span
                        class="inline-flex rounded-full border border-slate-200 bg-white ps-2.5 pe-2.5 py-0.5 text-xs font-medium text-slate-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300"
                      >
                        {{ 'MAINTENANCE.CATEGORIES.' + ticket.category | transloco }}
                      </span>
                    </div>

                    <h2 class="text-base font-bold text-slate-900 dark:text-slate-100">
                      {{ ticket.title }}
                    </h2>
                    <p class="text-sm text-slate-600 dark:text-slate-300">
                      {{ ticket.description }}
                    </p>

                    <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-500 dark:text-slate-400">
                      <span [attr.data-testid]="'ticket-assignee-' + ticket.id">
                        {{ 'MAINTENANCE.LIST.COLUMNS.ASSIGNEE' | transloco }}:
                        <strong class="font-semibold text-slate-700 dark:text-slate-200">
                          @if (ticket.assignedStaffId !== null) {
                            {{ assigneeDisplay(ticket.assignedStaffId) }}
                          } @else {
                            {{ 'MAINTENANCE.LIST.COLUMNS.UNASSIGNED' | transloco }}
                          }
                        </strong>
                      </span>
                      <span>
                        {{ 'MAINTENANCE.LIST.COLUMNS.CREATED_AT' | transloco }}:
                        {{ ticket.createdAt | date: 'medium' : undefined : dateLocale() }}
                      </span>
                      @if (ticket.preferredVisitTime) {
                        <span>
                          {{ 'MAINTENANCE.LIST.PREFERRED_VISIT_TIME' | transloco }}
                          {{ ticket.preferredVisitTime }}
                        </span>
                      }
                    </div>
                  </div>

                  <div class="flex shrink-0 flex-wrap items-center gap-2 lg:justify-end">
                    @if (canAssign() && (ticket.status === 'OPEN' || ticket.status === 'ASSIGNED')) {
                      @let staffOptions = assignableStaffFor(ticket);
                      @if (staffOptions.length > 0) {
                        <select
                          [attr.data-testid]="'assign-select-' + ticket.id"
                          [attr.aria-label]="'MAINTENANCE.LIST.COLUMNS.ASSIGNEE' | transloco"
                          [disabled]="busyTicketId() === ticket.id"
                          [value]="selectedStaffValue(ticket.id)"
                          (change)="onSelectStaff(ticket.id, $event)"
                          class="rounded-lg border border-slate-300 bg-white ps-3 pe-3 py-1.5 text-xs text-slate-900 focus:border-emerald-600 focus:outline-hidden disabled:opacity-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
                        >
                          <option value="">
                            {{ 'MAINTENANCE.LIST.ACTIONS.SELECT_STAFF' | transloco }}
                          </option>
                          @for (staff of staffOptions; track staff.id) {
                            <option [value]="staff.id">{{ staff.username }}</option>
                          }
                        </select>
                        <app-ui-button
                          variant="primary"
                          type="button"
                          [attr.data-testid]="'assign-btn-' + ticket.id"
                          [disabled]="busyTicketId() === ticket.id || selectedStaffId(ticket.id) === null"
                          (clicked)="assignTicket(ticket)"
                        >
                          {{
                            (ticket.status === 'ASSIGNED'
                              ? 'MAINTENANCE.LIST.ACTIONS.CONFIRM_REASSIGN'
                              : 'MAINTENANCE.LIST.ACTIONS.CONFIRM_ASSIGN') | transloco
                          }}
                        </app-ui-button>
                      } @else if (ticket.status === 'ASSIGNED' && availableStaff().length > 0) {
                        <span class="text-xs text-slate-500 dark:text-slate-400">
                          {{ 'MAINTENANCE.LIST.NO_ALTERNATE_STAFF' | transloco }}
                        </span>
                      }
                    }

                    @if (canOperateAsStaff() && ticket.status === 'ASSIGNED') {
                      <app-ui-button
                        variant="primary"
                        type="button"
                        [attr.data-testid]="'start-btn-' + ticket.id"
                        [disabled]="busyTicketId() === ticket.id"
                        (clicked)="startTicket(ticket)"
                      >
                        {{ 'MAINTENANCE.LIST.ACTIONS.START' | transloco }}
                      </app-ui-button>
                    }

                    @if (canOperateAsStaff() && ticket.status === 'IN_PROGRESS') {
                      <app-ui-button
                        variant="primary"
                        type="button"
                        [attr.data-testid]="'resolve-btn-' + ticket.id"
                        [disabled]="busyTicketId() === ticket.id"
                        (clicked)="resolveTicket(ticket)"
                      >
                        {{ 'MAINTENANCE.LIST.ACTIONS.RESOLVE' | transloco }}
                      </app-ui-button>
                    }

                    <app-ui-button
                      variant="outline"
                      type="button"
                      [attr.data-testid]="'history-btn-' + ticket.id"
                      (clicked)="openHistoryPanel(ticket)"
                    >
                      {{ 'MAINTENANCE.LIST.ACTIONS.VIEW_HISTORY' | transloco }}
                    </app-ui-button>
                  </div>
                </div>
              </article>
            }
          </div>

          <nav
            data-testid="tickets-pagination"
            class="mt-6 flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 pt-4 dark:border-slate-800"
          >
            <button
              type="button"
              data-testid="pagination-prev"
              [disabled]="currentPage() === 0 || loading()"
              (click)="goToPage(currentPage() - 1)"
              class="cursor-pointer rounded-xl border border-slate-300 bg-white ps-4 pe-4 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              {{ 'MAINTENANCE.LIST.PAGINATION.PREVIOUS' | transloco }}
            </button>
            <span class="text-xs font-semibold text-slate-600 dark:text-slate-300">
              {{
                'MAINTENANCE.LIST.PAGINATION.SUMMARY'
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
              {{ 'MAINTENANCE.LIST.PAGINATION.NEXT' | transloco }}
            </button>
          </nav>
        }
      </div>

      @if (selectedHistoryTicket(); as historyTicket) {
        <app-ticket-history-panel
          [ticket]="historyTicket"
          [staffNameById]="staffNameMap()"
          [refreshVersion]="historyRefreshVersion()"
          (closed)="closeHistoryPanel()"
        />
      }
    </section>
  `,
})
export class MaintenanceTicketsComponent implements OnInit {
  private readonly maintenanceService = inject(MaintenanceService);
  private readonly tokenStorage = inject(TokenStorageService);
  private readonly languageService = inject(LanguageService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute, { optional: true });

  readonly propertyIdInput = input<number | null>(null);
  readonly embedded = input<boolean>(false);
  readonly requestNewTicket = output<void>();

  protected readonly statuses = TICKET_STATUSES;
  protected readonly priorities = TICKET_PRIORITIES;
  protected readonly categories = TICKET_CATEGORIES;
  protected readonly sortByOptions = MAINTENANCE_TICKET_SORT_BY;
  protected readonly sortDirOptions = SORT_DIRECTIONS;

  protected readonly tickets = signal<MaintenanceTicketResponse[]>([]);
  protected readonly availableStaff = signal<MaintenanceStaffOptionResponse[]>([]);
  protected readonly staffLoaded = signal(false);
  protected readonly staffLoadFailed = signal(false);
  protected readonly loading = signal(false);
  protected readonly busyTicketId = signal<number | null>(null);

  protected readonly propertyIdFilter = signal('');
  protected readonly propertyIdFilterError = signal(false);
  protected readonly statusFilter = signal<TicketStatus | ''>('');
  protected readonly priorityFilter = signal<TicketPriority | ''>('');
  protected readonly categoryFilter = signal<TicketCategory | ''>('');
  protected readonly sortBy = signal<MaintenanceTicketSortBy>('CREATED_AT');
  protected readonly sortDir = signal<SortDirection>('DESC');

  protected readonly currentPage = signal(0);
  protected readonly totalPages = signal(0);
  protected readonly totalElements = signal(0);

  protected readonly selectedStaffByTicket = signal<Record<number, number | null>>({});
  protected readonly selectedHistoryTicket = signal<MaintenanceTicketResponse | null>(null);
  protected readonly historyRefreshVersion = signal(0);
  protected readonly toastKey = signal<string | null>(null);
  protected readonly toastTicketId = signal<number | null>(null);
  protected readonly errorKey = signal<string | null>(null);
  protected readonly errorDetail = signal<string | null>(null);

  protected readonly staffNameMap = computed<Record<number, string>>(() => {
    const map: Record<number, string> = {};
    for (const staff of this.availableStaff()) {
      map[staff.id] = staff.username;
    }
    return map;
  });

  protected readonly lockedPropertyId = computed(() =>
    this.embedded() ? parsePositiveInt(this.propertyIdInput()) : null,
  );
  protected readonly canAssign = computed(() =>
    this.tokenStorage.hasRole('OWNER', 'AGENT', 'ADMIN'),
  );
  protected readonly canOperateAsStaff = computed(() =>
    this.tokenStorage.hasRole('MAINTENANCE_STAFF'),
  );
  protected readonly canSubmitTicket = computed(() =>
    this.tokenStorage.hasRole('BUYER_TENANT'),
  );
  protected readonly subtitleKey = computed(() => {
    if (this.tokenStorage.hasRole('ADMIN')) {
      return 'MAINTENANCE.LIST.SUBTITLE_ADMIN';
    }
    if (this.tokenStorage.hasRole('OWNER', 'AGENT')) {
      return 'MAINTENANCE.LIST.SUBTITLE_MANAGER';
    }
    if (this.tokenStorage.hasRole('MAINTENANCE_STAFF')) {
      return 'MAINTENANCE.LIST.SUBTITLE_STAFF';
    }
    return 'MAINTENANCE.LIST.SUBTITLE_TENANT';
  });

  protected readonly dateLocale = computed(() =>
    this.languageService.currentLang() === 'ar' ? 'ar' : 'en-US',
  );

  private initialized = false;
  private lastEmbeddedPropertyId: number | null = null;
  private activeListSub?: Subscription;

  constructor() {
    this.destroyRef.onDestroy(() => this.activeListSub?.unsubscribe());

    effect(() => {
      const scopedId = this.lockedPropertyId();
      if (this.initialized && scopedId !== null && scopedId !== this.lastEmbeddedPropertyId) {
        this.lastEmbeddedPropertyId = scopedId;
        // Run state reset and fetch untracked so filter/page signals never become dependencies of this effect.
        untracked(() => {
          this.resetEmbeddedState();
          this.loadTickets();
        });
      }
    });
  }

  ngOnInit(): void {
    if (!this.embedded()) {
      const queryPropId = parsePositiveInt(
        this.route?.snapshot?.queryParamMap?.get('propertyId'),
      );
      if (queryPropId !== null) {
        this.propertyIdFilter.set(String(queryPropId));
      }
    } else {
      this.lastEmbeddedPropertyId = this.lockedPropertyId();
    }

    if (this.canAssign()) {
      this.loadAvailableStaff();
    }

    this.initialized = true;
    this.loadTickets();
  }

  protected onPropertyIdFilterChange(event: Event): void {
    const value = (event.target as HTMLInputElement).value.trim();
    this.propertyIdFilter.set(value);
    if (value.length > 0 && parsePositiveInt(value) === null) {
      this.propertyIdFilterError.set(true);
      return;
    }
    this.propertyIdFilterError.set(false);
    this.currentPage.set(0);
    this.loadTickets();
  }

  protected onStatusFilterChange(event: Event): void {
    this.statusFilter.set((event.target as HTMLSelectElement).value as TicketStatus | '');
    this.currentPage.set(0);
    this.loadTickets();
  }

  protected onPriorityFilterChange(event: Event): void {
    this.priorityFilter.set((event.target as HTMLSelectElement).value as TicketPriority | '');
    this.currentPage.set(0);
    this.loadTickets();
  }

  protected onCategoryFilterChange(event: Event): void {
    this.categoryFilter.set((event.target as HTMLSelectElement).value as TicketCategory | '');
    this.currentPage.set(0);
    this.loadTickets();
  }

  protected onSortByChange(event: Event): void {
    this.sortBy.set((event.target as HTMLSelectElement).value as MaintenanceTicketSortBy);
    this.currentPage.set(0);
    this.loadTickets();
  }

  protected onSortDirChange(event: Event): void {
    this.sortDir.set((event.target as HTMLSelectElement).value as SortDirection);
    this.currentPage.set(0);
    this.loadTickets();
  }

  protected resetFilters(): void {
    if (!this.embedded()) {
      this.propertyIdFilter.set('');
      this.propertyIdFilterError.set(false);
    }
    this.statusFilter.set('');
    this.priorityFilter.set('');
    this.categoryFilter.set('');
    this.sortBy.set('CREATED_AT');
    this.sortDir.set('DESC');
    this.currentPage.set(0);
    this.loadTickets();
  }

  protected goToPage(page: number): void {
    if (page < 0 || (this.totalPages() > 0 && page >= this.totalPages())) {
      return;
    }
    this.currentPage.set(page);
    this.loadTickets();
  }

  // Excludes the ticket's current assignee on ASSIGNED tickets so managers cannot trigger same-staff 409.
  protected assignableStaffFor(ticket: MaintenanceTicketResponse): MaintenanceStaffOptionResponse[] {
    const staff = this.availableStaff();
    if (ticket.status === 'ASSIGNED' && ticket.assignedStaffId !== null) {
      return staff.filter((option) => option.id !== ticket.assignedStaffId);
    }
    return staff;
  }

  protected assigneeDisplay(staffId: number): string {
    return this.staffNameMap()[staffId] ?? `#${staffId}`;
  }

  protected openHistoryPanel(ticket: MaintenanceTicketResponse): void {
    this.selectedHistoryTicket.set(ticket);
  }

  protected closeHistoryPanel(): void {
    this.selectedHistoryTicket.set(null);
  }

  protected selectedStaffId(ticketId: number): number | null {
    return this.selectedStaffByTicket()[ticketId] ?? null;
  }

  protected selectedStaffValue(ticketId: number): string {
    const selected = this.selectedStaffId(ticketId);
    return selected !== null ? String(selected) : '';
  }

  protected onSelectStaff(ticketId: number, event: Event): void {
    const staffId = parsePositiveInt((event.target as HTMLSelectElement).value);
    this.selectedStaffByTicket.update((map) => ({ ...map, [ticketId]: staffId }));
  }

  protected assignTicket(ticket: MaintenanceTicketResponse): void {
    const staffId = this.selectedStaffId(ticket.id);
    if (staffId === null || this.busyTicketId() !== null) {
      return;
    }
    const wasAssigned = ticket.status === 'ASSIGNED';
    this.busyTicketId.set(ticket.id);
    this.dismissError();
    this.dismissToast();

    this.maintenanceService.assignTicket(ticket.id, { staffId }).subscribe({
      next: (updated) => {
        this.busyTicketId.set(null);
        this.replaceTicket(updated);
        this.selectedStaffByTicket.update((map) => ({ ...map, [ticket.id]: null }));
        this.showToast(
          wasAssigned ? 'MAINTENANCE.LIST.TOASTS.REASSIGNED' : 'MAINTENANCE.LIST.TOASTS.ASSIGNED',
          updated.id,
        );
      },
      error: (err: HttpErrorResponse) => {
        this.busyTicketId.set(null);
        this.handleActionError(err);
      },
    });
  }

  protected startTicket(ticket: MaintenanceTicketResponse): void {
    if (this.busyTicketId() !== null) {
      return;
    }
    this.busyTicketId.set(ticket.id);
    this.dismissError();
    this.dismissToast();

    this.maintenanceService.startTicket(ticket.id).subscribe({
      next: (updated) => {
        this.busyTicketId.set(null);
        this.replaceTicket(updated);
        this.showToast('MAINTENANCE.LIST.TOASTS.STARTED', updated.id);
      },
      error: (err: HttpErrorResponse) => {
        this.busyTicketId.set(null);
        this.handleActionError(err);
      },
    });
  }

  protected resolveTicket(ticket: MaintenanceTicketResponse): void {
    if (this.busyTicketId() !== null) {
      return;
    }
    this.busyTicketId.set(ticket.id);
    this.dismissError();
    this.dismissToast();

    this.maintenanceService.resolveTicket(ticket.id).subscribe({
      next: (updated) => {
        this.busyTicketId.set(null);
        this.replaceTicket(updated);
        this.showToast('MAINTENANCE.LIST.TOASTS.RESOLVED', updated.id);
      },
      error: (err: HttpErrorResponse) => {
        this.busyTicketId.set(null);
        this.handleActionError(err);
      },
    });
  }

  protected dismissToast(): void {
    this.toastKey.set(null);
    this.toastTicketId.set(null);
  }

  protected dismissError(): void {
    this.errorKey.set(null);
    this.errorDetail.set(null);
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

  protected priorityBadgeClass(priority: TicketPriority): string {
    switch (priority) {
      case 'URGENT':
        return 'border-rose-200 bg-rose-50 text-rose-800 dark:border-rose-800 dark:bg-rose-950/60 dark:text-rose-300';
      case 'HIGH':
        return 'border-orange-200 bg-orange-50 text-orange-800 dark:border-orange-800 dark:bg-orange-950/60 dark:text-orange-300';
      case 'MEDIUM':
        return 'border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/60 dark:text-amber-300';
      case 'LOW':
        return 'border-slate-200 bg-slate-100 text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300';
    }
  }

  private loadAvailableStaff(): void {
    this.staffLoadFailed.set(false);
    this.maintenanceService.listAvailableStaff().subscribe({
      next: (staff) => {
        this.availableStaff.set(staff);
        this.staffLoaded.set(true);
      },
      error: () => {
        this.availableStaff.set([]);
        this.staffLoaded.set(true);
        this.staffLoadFailed.set(true);
      },
    });
  }

  private resetEmbeddedState(): void {
    this.currentPage.set(0);
    this.statusFilter.set('');
    this.priorityFilter.set('');
    this.categoryFilter.set('');
    this.sortBy.set('CREATED_AT');
    this.sortDir.set('DESC');
    this.selectedStaffByTicket.set({});
    this.selectedHistoryTicket.set(null);
    this.dismissToast();
    this.dismissError();
  }

  private loadTickets(preserveError = false): void {
    this.activeListSub?.unsubscribe();
    this.loading.set(true);
    if (!preserveError) {
      this.dismissError();
    }

    const query = this.buildQuery();
    this.activeListSub = this.maintenanceService.listTickets(query).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.tickets.set(res.content);
        this.currentPage.set(res.page);
        this.totalPages.set(res.totalPages);
        this.totalElements.set(res.totalElements);
      },
      error: (err: HttpErrorResponse) => {
        this.loading.set(false);
        this.applyHttpError(err, 'MAINTENANCE.ERRORS.LOAD_FAILED');
      },
    });
  }

  private buildQuery(): MaintenanceTicketQuery {
    const query: MaintenanceTicketQuery = {
      sortBy: this.sortBy(),
      sortDir: this.sortDir(),
      page: this.currentPage(),
      size: PAGE_SIZE,
    };

    const propertyId = this.embedded()
      ? this.lockedPropertyId()
      : parsePositiveInt(this.propertyIdFilter());
    if (propertyId !== null) {
      query.propertyId = propertyId;
    }
    if (this.statusFilter()) {
      query.status = this.statusFilter() as TicketStatus;
    }
    if (this.priorityFilter()) {
      query.priority = this.priorityFilter() as TicketPriority;
    }
    if (this.categoryFilter()) {
      query.category = this.categoryFilter() as TicketCategory;
    }
    return query;
  }

  private replaceTicket(updated: MaintenanceTicketResponse): void {
    this.tickets.update((list) => list.map((item) => (item.id === updated.id ? updated : item)));
    // Keep an open history drawer synced and force a history re-fetch for the mutated ticket.
    if (this.selectedHistoryTicket()?.id === updated.id) {
      this.selectedHistoryTicket.set(updated);
      this.historyRefreshVersion.update((version) => version + 1);
    }
  }

  private showToast(key: string, ticketId: number): void {
    this.toastKey.set(key);
    this.toastTicketId.set(ticketId);
  }

  private handleActionError(err: HttpErrorResponse): void {
    this.applyHttpError(err, 'MAINTENANCE.ERRORS.ACTION_FAILED');
    // Reload on 409 conflict so stale ticket statuses refresh immediately while preserving the alert.
    if (err.status === 409) {
      this.loadTickets(true);
    }
  }

  private applyHttpError(err: HttpErrorResponse, fallbackKey: string): void {
    const problem =
      err.error && typeof err.error === 'object' ? (err.error as Partial<ProblemDetail>) : null;
    const detail =
      typeof problem?.detail === 'string' && problem.detail.trim().length > 0
        ? problem.detail.trim()
        : null;

    if (err.status === 400) {
      this.errorKey.set('MAINTENANCE.ERRORS.VALIDATION_400');
      this.errorDetail.set(detail);
      return;
    }
    if (err.status === 401) {
      this.errorKey.set('MAINTENANCE.ERRORS.UNAUTHORIZED_401');
      this.errorDetail.set(null);
      return;
    }
    if (err.status === 403) {
      this.errorKey.set('MAINTENANCE.ERRORS.FORBIDDEN_403');
      this.errorDetail.set(detail);
      return;
    }
    if (err.status === 404) {
      this.errorKey.set('MAINTENANCE.ERRORS.NOT_FOUND_404');
      this.errorDetail.set(detail);
      return;
    }
    if (err.status === 409) {
      this.errorKey.set('MAINTENANCE.ERRORS.CONFLICT_409');
      this.errorDetail.set(detail);
      return;
    }
    this.errorKey.set(fallbackKey);
    this.errorDetail.set(detail);
  }
}
