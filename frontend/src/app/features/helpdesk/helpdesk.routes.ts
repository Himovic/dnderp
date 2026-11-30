import { Routes } from '@angular/router';

/** ERP support tickets (P1-P4, SLA). */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./helpdesk').then((m) => m.Helpdesk) },
];
