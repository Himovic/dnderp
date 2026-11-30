import { Routes } from '@angular/router';

/** quality feature area (delivered in phase 7). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'quality', phase: 7 },
  },
];
