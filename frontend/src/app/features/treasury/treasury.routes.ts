import { Routes } from '@angular/router';

/** treasury feature area (delivered in phase 2). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'treasury', phase: 2 },
  },
];
