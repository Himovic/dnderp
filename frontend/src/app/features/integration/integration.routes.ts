import { Routes } from '@angular/router';

/** integration feature area (delivered in phase 11). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'integration', phase: 11 },
  },
];
