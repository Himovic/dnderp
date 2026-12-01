import { Routes } from '@angular/router';

/** Planning: forecasts, MRP runs with capacity check, finite-capacity schedule. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./planning').then((m) => m.Planning) },
];

export type Row = Record<string, unknown>;
