import { Routes } from '@angular/router';

/** dms feature area (delivered in phase 1). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'dms', phase: 1 },
  },
];
