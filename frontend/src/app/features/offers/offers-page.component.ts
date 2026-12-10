import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { TokenStorageService } from '../../core/services/token-storage.service';
import { Offer, OfferAction } from './models/offer.model';
import { OfferService } from './services/offer.service';
import { LocalizedCurrencyPipe } from '../../shared/pipes/localized-currency.pipe';

@Component({
  selector: 'app-offers-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, FormsModule, RouterLink, TranslocoPipe, LocalizedCurrencyPipe],
  template: `
    <section class="mx-auto max-w-6xl space-y-6 text-start">
      <header class="rounded-2xl border border-slate-200 bg-white p-6 dark:border-slate-800 dark:bg-slate-900">
        <h1 class="text-2xl font-extrabold text-slate-900 dark:text-slate-100">{{ 'OFFERS.TITLE' | transloco }}</h1>
        <p class="mt-1 text-sm text-slate-600 dark:text-slate-400">{{ 'OFFERS.SUBTITLE' | transloco }}</p>
      </header>
      @if (errorKey()) {
        <div role="alert" class="rounded-xl bg-rose-50 p-4 text-sm text-rose-800 dark:bg-rose-950/50 dark:text-rose-200">{{ errorKey()! | transloco }}</div>
      }
      @if (loading()) {
        <p class="text-sm text-slate-500">{{ 'OFFERS.LOADING' | transloco }}</p>
      } @else if (!offers().length) {
        <div class="rounded-2xl border border-dashed border-slate-300 p-10 text-center text-slate-500 dark:border-slate-700">{{ 'OFFERS.EMPTY' | transloco }}</div>
      } @else {
        <div class="grid gap-4 lg:grid-cols-2">
          @for (offer of offers(); track offer.id) {
            <article class="space-y-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-2xs dark:border-slate-800 dark:bg-slate-900" [attr.data-testid]="'offer-' + offer.id">
              <div class="flex items-start justify-between gap-3">
                <div>
                  <a [routerLink]="['/listings', offer.propertyId]" class="font-bold text-slate-900 hover:text-emerald-700 dark:text-slate-100">{{ 'OFFERS.PROPERTY' | transloco }} #{{ offer.propertyId }}</a>
                  <p class="mt-1 text-xs text-slate-500">{{ sentByMe(offer) ? ('OFFERS.SENT' | transloco) : ('OFFERS.RECEIVED' | transloco) }} · {{ offer.createdAt | date:'mediumDate' }}</p>
                </div>
                <span class="rounded-full px-3 py-1 text-xs font-bold" [class]="statusClass(offer.status)">{{ ('OFFERS.STATUS.' + offer.status) | transloco }}</span>
              </div>
              <div class="text-2xl font-extrabold text-emerald-700 dark:text-emerald-400">{{ offer.amount | localizedCurrency: offer.currency: '1.2-2' }}</div>
              @if (offer.message) { <p class="text-sm text-slate-600 dark:text-slate-300">{{ offer.message }}</p> }
              <p class="text-xs text-slate-500">{{ 'OFFERS.EXPIRES' | transloco }} {{ offer.expiresAt | date:'medium' }}</p>
              @if (!sentByMe(offer) && canManageReceived() && offer.status === 'PENDING') {
                <div class="grid gap-2 border-t border-slate-100 pt-4 dark:border-slate-800">
                  <label class="text-xs font-semibold">{{ 'OFFERS.COUNTER_AMOUNT' | transloco }}
                    <input type="number" min="0.01" step="0.01" required [(ngModel)]="counterAmounts[offer.id]" class="mt-1 w-full rounded-lg border border-slate-300 bg-white p-2 text-sm dark:border-slate-700 dark:bg-slate-800" />
                  </label>
                  <label class="text-xs font-semibold">{{ 'OFFERS.CURRENCY' | transloco }}
                    <select [(ngModel)]="counterCurrencies[offer.id]" class="mt-1 w-full rounded-lg border border-slate-300 bg-white p-2 text-sm dark:border-slate-700 dark:bg-slate-800">
                      <option value="EGP">EGP</option><option value="USD">USD</option>
                    </select>
                  </label>
                  <label class="text-xs font-semibold">{{ 'OFFERS.MESSAGE' | transloco }}
                    <input maxlength="1000" [(ngModel)]="counterMessages[offer.id]" class="mt-1 w-full rounded-lg border border-slate-300 bg-white p-2 text-sm dark:border-slate-700 dark:bg-slate-800" />
                  </label>
                  <label class="text-xs font-semibold">{{ 'OFFERS.EXPIRY' | transloco }}
                    <input type="datetime-local" [min]="minExpiry" [(ngModel)]="counterExpiries[offer.id]" class="mt-1 w-full rounded-lg border border-slate-300 bg-white p-2 text-sm dark:border-slate-700 dark:bg-slate-800" />
                  </label>
                  <div class="flex flex-wrap gap-2">
                    <button type="button" (click)="decide(offer, 'accept')" [disabled]="busyId() === offer.id" class="rounded-lg bg-emerald-600 px-3 py-2 text-sm font-semibold text-white disabled:opacity-50">{{ 'OFFERS.ACCEPT' | transloco }}</button>
                    <button type="button" (click)="counter(offer)" [disabled]="busyId() === offer.id || !counterAmounts[offer.id]" class="rounded-lg bg-amber-500 px-3 py-2 text-sm font-semibold text-white disabled:opacity-50">{{ 'OFFERS.COUNTER' | transloco }}</button>
                    <button type="button" (click)="decide(offer, 'reject')" [disabled]="busyId() === offer.id" class="rounded-lg bg-rose-600 px-3 py-2 text-sm font-semibold text-white disabled:opacity-50">{{ 'OFFERS.REJECT' | transloco }}</button>
                  </div>
                </div>
              }
              @if (sentByMe(offer) && offer.status === 'COUNTERED') {
                <div class="flex gap-2 border-t border-slate-100 pt-4 dark:border-slate-800">
                  <button type="button" (click)="decide(offer, 'accept')" [disabled]="busyId() === offer.id" class="rounded-lg bg-emerald-600 px-3 py-2 text-sm font-semibold text-white disabled:opacity-50">{{ 'OFFERS.ACCEPT' | transloco }}</button>
                  <button type="button" (click)="decide(offer, 'reject')" [disabled]="busyId() === offer.id" class="rounded-lg bg-rose-600 px-3 py-2 text-sm font-semibold text-white disabled:opacity-50">{{ 'OFFERS.REJECT' | transloco }}</button>
                </div>
              }
              @if (!sentByMe(offer) && canManageReceived() && offer.status === 'ACCEPTED') {
                <div class="flex gap-2 border-t border-slate-100 pt-4 dark:border-slate-800">
                  <a
                    routerLink="/contracts/new"
                    [queryParams]="{ offerId: offer.id }"
                    [attr.data-testid]="'create-contract-' + offer.id"
                    class="inline-flex items-center justify-center rounded-lg bg-emerald-600 ps-3 pe-3 py-2 text-sm font-semibold text-white transition hover:bg-emerald-700"
                  >
                    {{ 'OFFERS.CREATE_CONTRACT' | transloco }}
                  </a>
                </div>
              }
            </article>
          }
        </div>
      }
    </section>
  `,
})
export class OffersPageComponent implements OnInit {
  private readonly service = inject(OfferService);
  private readonly tokenStorage = inject(TokenStorageService);
  readonly offers = signal<Offer[]>([]);
  readonly loading = signal(true);
  readonly busyId = signal<number | null>(null);
  readonly errorKey = signal<string | null>(null);
  readonly canManageReceived = computed(() => this.tokenStorage.hasRole('OWNER', 'AGENT'));
  readonly counterAmounts: Record<number, number | null> = {};
  readonly counterMessages: Record<number, string> = {};
  readonly counterCurrencies: Record<number, 'EGP' | 'USD'> = {};
  readonly counterExpiries: Record<number, string> = {};
  readonly minExpiry = toLocalDateTimeInput(new Date(Date.now() + 60_000));

  ngOnInit(): void { this.load(); }

  sentByMe(offer: Offer): boolean {
    return offer.buyerId === this.tokenStorage.currentUserId();
  }

  statusClass(status: string): string {
    return status === 'ACCEPTED' ? 'bg-emerald-100 text-emerald-800' : status === 'REJECTED' || status === 'EXPIRED' ? 'bg-rose-100 text-rose-800' : status === 'COUNTERED' ? 'bg-amber-100 text-amber-800' : 'bg-sky-100 text-sky-800';
  }

  counter(offer: Offer): void {
    const amount = Number(this.counterAmounts[offer.id]);
    if (!Number.isFinite(amount) || amount <= 0) return;
    const expiry = this.counterExpiries[offer.id];
    if (expiry && new Date(expiry).getTime() <= Date.now()) {
      this.errorKey.set('OFFERS.ERRORS.EXPIRY');
      return;
    }
    const action: OfferAction = { amount, currency: this.counterCurrencies[offer.id] ?? offer.currency, message: this.counterMessages[offer.id] || '', expiresAt: expiry ? new Date(expiry).toISOString() : undefined };
    this.run(offer, this.service.counter(offer.id, action));
  }

  decide(offer: Offer, decision: 'accept' | 'reject'): void {
    this.run(offer, decision === 'accept' ? this.service.accept(offer.id) : this.service.reject(offer.id));
  }

  private load(): void {
    this.loading.set(true);
    this.errorKey.set(null);
    this.service.getMyOffers().subscribe({ next: (items) => { this.offers.set(items); this.loading.set(false); }, error: (err: HttpErrorResponse) => { this.errorKey.set(err.status === 401 ? 'OFFERS.ERRORS.UNAUTHORIZED' : err.status === 403 ? 'OFFERS.ERRORS.FORBIDDEN' : 'OFFERS.ERRORS.LOAD'); this.loading.set(false); } });
  }

  private run(offer: Offer, request: import('rxjs').Observable<Offer>): void {
    this.busyId.set(offer.id);
    this.errorKey.set(null);
    request.subscribe({ next: (updated) => { this.offers.update((items) => items.map((item) => item.id === updated.id ? updated : item)); this.busyId.set(null); }, error: (err: HttpErrorResponse) => { this.errorKey.set(err.status === 409 ? 'OFFERS.ERRORS.CONFLICT' : err.status === 403 ? 'OFFERS.ERRORS.FORBIDDEN' : 'OFFERS.ERRORS.ACTION'); this.busyId.set(null); } });
  }
}

function toLocalDateTimeInput(value: Date): string {
  const local = new Date(value.getTime() - value.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 16);
}
