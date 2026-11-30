import { Routes } from '@angular/router';

/** hr feature area (delivered in phase 9). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'hr', phase: 9 },
  },
];
