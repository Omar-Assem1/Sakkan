import { Routes } from '@angular/router';
import { roleGuard } from '../../core/guards/role.guard';

export const OFFERS_ROUTES: Routes = [
  {
    path: '',
    canMatch: [roleGuard('BUYER_TENANT', 'OWNER', 'AGENT')],
    loadComponent: () => import('./offers-page.component').then((m) => m.OffersPageComponent),
    title: 'Sakan',
  },
];
