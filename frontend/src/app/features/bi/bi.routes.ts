import { Routes } from '@angular/router';

/** bi feature area (delivered in phase 10). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'bi', phase: 10 },
  },
];
