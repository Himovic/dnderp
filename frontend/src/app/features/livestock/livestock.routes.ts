import { Routes } from '@angular/router';

/** Livestock: herd, purchases, inspections, slaughter and live sales. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./herd').then((m) => m.Herd) },
];

export type Row = Record<string, unknown>;
