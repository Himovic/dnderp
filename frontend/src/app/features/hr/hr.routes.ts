import { Routes } from '@angular/router';

/** Human resources: overview, employees, hiring, leave, training, appraisals. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'overview' },
  { path: 'overview', loadComponent: () => import('./overview').then((m) => m.HrOverview) },
  { path: 'employees', loadComponent: () => import('./employees').then((m) => m.Employees) },
  { path: 'employees/:id', loadComponent: () => import('./employee-detail').then((m) => m.EmployeeDetail) },
  { path: 'hiring', loadComponent: () => import('./hiring').then((m) => m.Hiring) },
  { path: 'leave', loadComponent: () => import('./leave').then((m) => m.Leave) },
  { path: 'training', loadComponent: () => import('./training').then((m) => m.Training) },
  { path: 'appraisals', loadComponent: () => import('./appraisals').then((m) => m.Appraisals) },
];

export const HR_TABS = ['overview', 'employees', 'hiring', 'leave', 'training', 'appraisals'];

export type Row = Record<string, unknown>;
