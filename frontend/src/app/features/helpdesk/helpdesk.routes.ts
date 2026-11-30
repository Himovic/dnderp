import { Routes } from '@angular/router';

/** helpdesk feature area (delivered in phase 1). */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('../module-placeholder/module-placeholder').then((m) => m.ModulePlaceholder),
    data: { domain: 'helpdesk', phase: 1 },
  },
];
