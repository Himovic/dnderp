import { Routes } from '@angular/router';

/** General ledger: entries, reports, closing, set-up. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'entries' },
  { path: 'entries', loadComponent: () => import('./entries').then((m) => m.Entries) },
  { path: 'entries/new', loadComponent: () => import('./entry-form').then((m) => m.EntryForm) },
  { path: 'entries/:id', loadComponent: () => import('./entry-detail').then((m) => m.EntryDetail) },
  { path: 'reports', loadComponent: () => import('./reports').then((m) => m.Reports) },
  { path: 'closing', loadComponent: () => import('./closing').then((m) => m.Closing) },
  { path: 'setup', loadComponent: () => import('./setup').then((m) => m.Setup) },
];
