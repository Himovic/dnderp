import { Routes } from '@angular/router';

/** Customer portal: account, catalogue and order, orders, invoices and statement. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./my-space').then((m) => m.MySpace) },
];

export type Row = Record<string, unknown>;
