import { Routes } from '@angular/router';

/** Administration (platform): users, roles, SoD, audit, imports, console. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'users' },
  { path: 'users', loadComponent: () => import('./users').then((m) => m.Users) },
  { path: 'users/:username', loadComponent: () => import('./user-detail').then((m) => m.UserDetail) },
  { path: 'roles', loadComponent: () => import('./roles').then((m) => m.Roles) },
  { path: 'sod', loadComponent: () => import('./sod').then((m) => m.Sod) },
  { path: 'audit', loadComponent: () => import('./audit').then((m) => m.Audit) },
  { path: 'security', loadComponent: () => import('./security').then((m) => m.Security) },
  { path: 'operations', loadComponent: () => import('./operations').then((m) => m.Operations) },
  { path: 'imports', loadComponent: () => import('./imports').then((m) => m.Imports) },
  { path: 'console', loadComponent: () => import('./console').then((m) => m.Console) },
];
