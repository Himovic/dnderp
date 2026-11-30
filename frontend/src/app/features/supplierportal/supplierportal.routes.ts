import { Routes } from '@angular/router';

/** Supplier portal: self-service for suppliers, account administration for purchasing. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./portal').then((m) => m.Portal) },
];
