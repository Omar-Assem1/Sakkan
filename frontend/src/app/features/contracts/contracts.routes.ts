import { Routes } from '@angular/router';

export const CONTRACTS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./my-contracts/my-contracts.component').then((m) => m.MyContractsComponent),
  },
];
