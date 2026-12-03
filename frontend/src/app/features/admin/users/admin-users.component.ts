import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { TranslocoDirective } from '@jsverse/transloco';
import { AdminRole, AdminUserResponse } from '../models/admin-user.models';
import { AdminUserFilters, AdminUserService } from '../services/admin-user.service';

const ROLES: AdminRole[] = ['BUYER_TENANT', 'OWNER', 'AGENT', 'MAINTENANCE_STAFF', 'ADMIN'];

@Component({
  selector: 'app-admin-users', standalone: true, imports: [TranslocoDirective],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-users.component.html'
})
export class AdminUsersComponent {
  private readonly service = inject(AdminUserService);
  readonly roles = ROLES;
  readonly users = signal<AdminUserResponse[]>([]);
  readonly isLoading = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly currentPage = signal(0);
  readonly totalPages = signal(0);
  readonly totalElements = signal(0);
  readonly query = signal('');
  readonly selectedRole = signal<AdminRole | null>(null);
  readonly selectedEnabled = signal<boolean | null>(null);
  readonly selectedSort = signal<string>('');
  readonly roleOptions = ROLES;
  readonly isCreateStaffOpen = signal(false);
  readonly isCreatingStaff = signal(false);
  readonly createStaffMessage = signal<string | null>(null);

  constructor() { this.load(); }

  load(): void {
    this.isLoading.set(true);
    this.errorMessage.set(null);
    this.service.list(this.filters(), this.currentPage(), 10).subscribe({
      next: (page) => {
        this.users.set(page.content); this.totalPages.set(page.totalPages);
        this.totalElements.set(page.totalElements); this.isLoading.set(false);
      },
      error: () => { this.errorMessage.set('ADMIN_USERS.ERRORS.LOAD_FAILED'); this.isLoading.set(false); }
    });
  }

  setQuery(value: string): void { this.query.set(value); }
  setRole(value: string): void { this.selectedRole.set(value ? value as AdminRole : null); }
  setEnabled(value: string): void { this.selectedEnabled.set(value === '' ? null : value === 'true'); }
  setSort(value: string): void { this.selectedSort.set(value); }
  applyFilters(): void { this.currentPage.set(0); this.load(); }
  previous(): void { if (this.currentPage() > 0) { this.currentPage.update((p) => p - 1); this.load(); } }
  next(): void { if (this.currentPage() + 1 < this.totalPages()) { this.currentPage.update((p) => p + 1); this.load(); } }
  hasRole(user: AdminUserResponse, role: AdminRole): boolean { return user.roles.includes(role); }

  openCreateStaff(): void {
    this.createStaffMessage.set(null);
    this.isCreateStaffOpen.set(true);
  }

  closeCreateStaff(): void {
    this.isCreateStaffOpen.set(false);
    this.createStaffMessage.set(null);
  }

  createStaff(event: SubmitEvent): void {
    event.preventDefault();
    if (!(event.currentTarget instanceof HTMLFormElement) || this.isCreatingStaff()) return;
    const form = event.currentTarget;
    if (!form.reportValidity()) return;
    const values = new FormData(form);
    this.isCreatingStaff.set(true);
    this.createStaffMessage.set(null);
    this.errorMessage.set(null);
    this.service.createStaff({
      username: String(values.get('username') ?? '').trim(),
      email: String(values.get('email') ?? '').trim(),
      phone: String(values.get('phone') ?? '').trim(),
      password: String(values.get('password') ?? '')
    }).subscribe({
      next: () => {
        this.isCreatingStaff.set(false);
        this.isCreateStaffOpen.set(false);
        this.createStaffMessage.set('ADMIN_USERS.CREATE_STAFF.CREATED');
        this.currentPage.set(0);
        this.load();
      },
      error: (error: HttpErrorResponse) => {
        this.isCreatingStaff.set(false);
        this.createStaffMessage.set(error.status === 409
          ? 'ADMIN_USERS.CREATE_STAFF.DUPLICATE'
          : 'ADMIN_USERS.CREATE_STAFF.FAILED');
      }
    });
  }

  toggle(user: AdminUserResponse, role: AdminRole): void {
    if (user.seededAdmin) return;
    this.errorMessage.set(null);
    const request = this.hasRole(user, role) ? this.service.revokeRole(user.id, role) : this.service.grantRole(user.id, role);
    request.subscribe({
      next: (updated) => this.users.update((users) => users.map((item) => item.id === updated.id ? updated : item)),
      error: (error: HttpErrorResponse) => {
        const key = error.status === 403 ? 'ACTION_FORBIDDEN' : error.status === 409 ? 'ACTION_CONFLICT' : 'ACTION_FAILED';
        this.errorMessage.set(`ADMIN_USERS.ERRORS.${key}`);
      }
    });
  }

  private filters(): AdminUserFilters {
    const f: AdminUserFilters = { q: this.query(), role: this.selectedRole(), enabled: this.selectedEnabled() };
    if (this.selectedSort()) {
      f.sort = this.selectedSort();
    }
    return f;
  }
}
