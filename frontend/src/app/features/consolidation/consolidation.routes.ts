import { Routes } from '@angular/router';

/** Group consolidation: perimeters, runs, consolidated trial balance and export. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./consolidation-page').then((m) => m.ConsolidationPage) },
];
