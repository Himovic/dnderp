import { Routes } from '@angular/router';

/** Taxes: dated rate tables (no code change) and G50 preparatory statement. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./tax-page').then((m) => m.TaxPage) },
];
