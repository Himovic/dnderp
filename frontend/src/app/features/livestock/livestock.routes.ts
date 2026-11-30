import { Routes } from '@angular/router';

/** livestock feature area (delivered in phase 6). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'livestock', phase: 6 },
  },
];
