import { Routes } from '@angular/router';

/** maintenance feature area (delivered in phase 8). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'maintenance', phase: 8 },
  },
];
