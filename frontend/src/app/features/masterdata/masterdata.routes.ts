import { Routes } from '@angular/router';

/** masterdata feature area (delivered in phase 1). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'masterdata', phase: 1 },
  },
];
