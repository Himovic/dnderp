import { Routes } from '@angular/router';

/** supplierportal feature area (delivered in phase 3). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'supplierportal', phase: 3 },
  },
];
