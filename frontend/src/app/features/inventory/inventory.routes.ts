import { Routes } from '@angular/router';

/** inventory feature area (delivered in phase 4). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'inventory', phase: 4 },
  },
];
