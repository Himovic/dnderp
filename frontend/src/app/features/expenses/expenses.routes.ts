import { Routes } from '@angular/router';

/** Expense reports: my reports, reports to process (approval, accounting control, reimbursement). */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'mine' },
  { path: 'mine', loadComponent: () => import('./reports').then((m) => m.ExpenseReports), data: { mine: true } },
  { path: 'all', loadComponent: () => import('./reports').then((m) => m.ExpenseReports), data: { mine: false } },
  { path: 'reports/:id', loadComponent: () => import('./report-detail').then((m) => m.ExpenseReportDetail) },
];

export const EXP_TABS = ['mine', 'all'];

export type Row = Record<string, unknown>;
