import { Routes } from '@angular/router';

/** warehouse feature area (delivered in phase 4). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'warehouse', phase: 4 },
  },
];
