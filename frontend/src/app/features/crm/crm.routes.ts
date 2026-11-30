import { Routes } from '@angular/router';

/** crm feature area (delivered in phase 5). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'crm', phase: 5 },
  },
];
