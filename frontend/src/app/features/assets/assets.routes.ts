import { Routes } from '@angular/router';

/** Fixed assets: register, commissioning, depreciation runs, disposals, physical inventory. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./register').then((m) => m.Register) },
];
