import { Routes } from '@angular/router';

/** expenses feature area (delivered in phase 9). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'expenses', phase: 9 },
  },
];
