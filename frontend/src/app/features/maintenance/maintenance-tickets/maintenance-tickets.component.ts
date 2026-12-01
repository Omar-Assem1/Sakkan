import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { TokenStorageService } from '../../../core/services/token-storage.service';

@Component({
  selector: 'app-maintenance-tickets',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, TranslocoPipe],
  template: `
    <section
      class="mx-auto max-w-5xl rounded-2xl border border-slate-200 bg-white ps-6 pe-6 py-8 text-start shadow-2xs transition-colors dark:border-slate-800 dark:bg-slate-900"
    >
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-2xl font-extrabold tracking-tight text-slate-900 dark:text-slate-100">
            {{ 'MAINTENANCE.LIST.TITLE' | transloco }}
          </h1>
          <p class="mt-1 text-sm text-slate-600 dark:text-slate-400">
            {{ 'MAINTENANCE.LIST.PLACEHOLDER' | transloco }}
          </p>
        </div>
        @if (canSubmitTicket()) {
          <a
            routerLink="/maintenance/new"
            data-testid="new-ticket-link"
            class="inline-flex items-center rounded-xl bg-emerald-600 ps-4 pe-4 py-2 text-sm font-semibold text-white shadow-2xs transition hover:bg-emerald-700 dark:hover:bg-emerald-500"
          >
            {{ 'MAINTENANCE.LIST.NEW_TICKET' | transloco }}
          </a>
        }
      </div>
    </section>
  `,
})
export class MaintenanceTicketsComponent {
  private readonly tokenStorage = inject(TokenStorageService);

  protected readonly canSubmitTicket = computed(() =>
    this.tokenStorage.hasRole('BUYER_TENANT'),
  );
}
