import { Routes } from '@angular/router';
import { roleGuard } from '../../core/guards/role.guard';

export const CONTRACTS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./my-contracts/my-contracts.component').then((m) => m.MyContractsComponent),
  },
  {
    path: 'new',
    canMatch: [roleGuard('OWNER', 'AGENT')],
    loadComponent: () =>
      import('./create-contract-form/create-contract-form.component').then(
        (m) => m.CreateContractFormComponent,
      ),
  },
];
