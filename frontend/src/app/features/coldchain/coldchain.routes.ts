import { Routes } from '@angular/router';

/** Cold chain: sensors (live state, readings, daily register), excursions and their acknowledgement. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'sensors' },
  { path: 'sensors', loadComponent: () => import('./sensors').then((m) => m.Sensors) },
  { path: 'excursions', loadComponent: () => import('./excursions').then((m) => m.Excursions) },
  { path: 'excursions/:id', loadComponent: () => import('./excursion-detail').then((m) => m.ExcursionDetail) },
];

export const COLD_TABS = ['sensors', 'excursions'];

export type Row = Record<string, unknown>;
