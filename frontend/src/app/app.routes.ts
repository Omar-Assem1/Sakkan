import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { roleGuard } from './core/guards/role.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'listings' },
  {
    path: 'auth',
    loadChildren: () => import('./features/auth/auth.routes').then((m) => m.AUTH_ROUTES),
  },
  {
    path: 'listings',
    loadChildren: () =>
      import('./features/listings/listings.routes').then((m) => m.LISTINGS_ROUTES),
  },
  {
    // Children are guarded per role (see viewings.routes.ts).
    path: 'viewings',
    canMatch: [authGuard],
    loadChildren: () =>
      import('./features/viewings/viewings.routes').then((m) => m.VIEWINGS_ROUTES),
  },
  {
    path: 'offers',
    canMatch: [authGuard],
    loadChildren: () => import('./features/offers/offers.routes').then((m) => m.OFFERS_ROUTES),
  },
  {
    path: 'contracts',
    canMatch: [roleGuard('BUYER_TENANT', 'OWNER', 'AGENT', 'ADMIN')],
    loadChildren: () =>
      import('./features/contracts/contracts.routes').then((m) => m.CONTRACTS_ROUTES),
  },
  {
    path: 'payments',
    canMatch: [roleGuard('BUYER_TENANT', 'OWNER', 'AGENT', 'ADMIN')],
    loadChildren: () =>
      import('./features/payments/payments.routes').then((m) => m.PAYMENTS_ROUTES),
  },
  {
    path: 'properties',
    canMatch: [roleGuard('OWNER', 'AGENT')],
    loadChildren: () =>
      import('./features/properties/properties.routes').then((m) => m.PROPERTIES_ROUTES),
  },
  {
    path: 'leads',
    canMatch: [roleGuard('OWNER', 'AGENT')],
    loadChildren: () => import('./features/leads/leads.routes').then((m) => m.LEADS_ROUTES),
  },
  {
    path: 'maintenance',
    canMatch: [roleGuard('BUYER_TENANT', 'OWNER', 'AGENT', 'MAINTENANCE_STAFF', 'ADMIN')],
    loadChildren: () =>
      import('./features/maintenance/maintenance.routes').then((m) => m.MAINTENANCE_ROUTES),
  },
  {
    path: 'admin',
    canMatch: [roleGuard('ADMIN')],
    loadChildren: () => import('./features/admin/admin.routes').then((m) => m.ADMIN_ROUTES),
  },
  {
    path: 'error',
    loadComponent: () =>
      import('./features/error/error-page.component').then((m) => m.ErrorPageComponent),
  },
  { path: '**', redirectTo: 'listings' },
];
