import { Routes } from '@angular/router';

/** purchasing feature area (delivered in phase 3). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'purchasing', phase: 3 },
  },
];
