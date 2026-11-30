import { Routes } from '@angular/router';

/** Import files: domiciliation, shipments, documents, customs clearance, landed costs. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./import-files').then((m) => m.ImportFiles) },
  { path: ':id', loadComponent: () => import('./import-file').then((m) => m.ImportFile) },
];
