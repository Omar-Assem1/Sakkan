import { Routes } from '@angular/router';

export const LEADS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./leads-inbox/leads-inbox.component').then((m) => m.LeadsInboxComponent),
    title: 'Sakan',
  },
];
