import { Routes } from '@angular/router';

/** Points of sale: registers, cashier screen, closing count and Z validation. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./registers').then((m) => m.Registers) },
  { path: 'sessions/:id', loadComponent: () => import('./cashier').then((m) => m.Cashier) },
];

export type Row = Record<string, unknown>;
