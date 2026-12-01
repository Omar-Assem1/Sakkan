import { Routes } from '@angular/router';
import { roleGuard } from '../../core/guards/role.guard';

const TENANT_ONLY = [roleGuard('BUYER_TENANT')];

export const MAINTENANCE_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./maintenance-tickets/maintenance-tickets.component').then(
        (m) => m.MaintenanceTicketsComponent,
      ),
    title: 'Sakan',
  },
  {
    path: 'new',
    canMatch: TENANT_ONLY,
    loadComponent: () =>
      import('./submit-ticket-form/submit-ticket-form.component').then(
        (m) => m.SubmitTicketFormComponent,
      ),
    title: 'Sakan',
  },
  {
    path: 'new/:propertyId',
    canMatch: TENANT_ONLY,
    loadComponent: () =>
      import('./submit-ticket-form/submit-ticket-form.component').then(
        (m) => m.SubmitTicketFormComponent,
      ),
    title: 'Sakan',
  },
];
