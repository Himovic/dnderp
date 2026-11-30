import { Routes } from '@angular/router';

/** budget feature area (delivered in phase 2). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'budget', phase: 2 },
  },
];
