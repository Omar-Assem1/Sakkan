import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { RouterModule } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { LeadResponse, LeadStatus } from '../models/lead.model';
import { LeadService } from '../services/lead.service';

@Component({
  selector: 'app-leads-inbox',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, DatePipe, RouterModule, TranslocoDirective],
  templateUrl: './leads-inbox.component.html',
})
export class LeadsInboxComponent implements OnInit {
  private readonly leadService = inject(LeadService);

  readonly statusFilters: LeadStatus[] = ['NEW', 'CONTACTED', 'CLOSED'];

  leads = signal<LeadResponse[]>([]);
  selectedStatus = signal<LeadStatus | null>(null);
  isLoading = signal<boolean>(false);
  updatingId = signal<number | null>(null);
  errorMessage = signal<string | null>(null);
  currentPage = signal<number>(0);
  totalPages = signal<number>(0);
  totalElements = signal<number>(0);

  ngOnInit(): void {
    this.loadLeads(0);
  }

  loadLeads(page = 0): void {
    this.isLoading.set(true);
    this.errorMessage.set(null);
    this.leadService.getLeads(this.selectedStatus(), page, 10).subscribe({
      next: (res) => {
        this.isLoading.set(false);
        this.leads.set(res.content);
        this.currentPage.set(res.page);
        this.totalPages.set(res.totalPages);
        this.totalElements.set(res.totalElements);
      },
      error: () => {
        this.isLoading.set(false);
        this.errorMessage.set('LEADS.ERRORS.LOAD_FAILED');
      },
    });
  }

  onFilterStatus(status: LeadStatus | null): void {
    this.selectedStatus.set(status);
    this.loadLeads(0);
  }

  onUpdateStatus(leadId: number, status: LeadStatus): void {
    this.updatingId.set(leadId);
    this.errorMessage.set(null);
    this.leadService.updateLeadStatus(leadId, status).subscribe({
      next: (updated) => {
        this.updatingId.set(null);
        this.leads.set(this.leads().map((l) => (l.id === leadId ? updated : l)));
      },
      error: () => {
        this.updatingId.set(null);
        this.errorMessage.set('LEADS.ERRORS.UPDATE_FAILED');
      },
    });
  }

  statusBadgeClass(status: LeadStatus): string {
    switch (status) {
      case 'NEW':
        return 'bg-sky-100 text-sky-800 dark:bg-sky-950/70 dark:text-sky-300';
      case 'CONTACTED':
        return 'bg-amber-100 text-amber-800 dark:bg-amber-950/70 dark:text-amber-300';
      case 'CLOSED':
        return 'bg-slate-200 text-slate-700 dark:bg-slate-800 dark:text-slate-300';
    }
  }
}
