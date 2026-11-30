import { Routes } from '@angular/router';

/** sales feature area (delivered in phase 5). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'sales', phase: 5 },
  },
];
