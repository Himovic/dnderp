import { Routes } from '@angular/router';

/** Document register (GED): attachments of every business object of the current company. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./dms').then((m) => m.Dms) },
];
