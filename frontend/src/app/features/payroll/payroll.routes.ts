import { Routes } from '@angular/router';

/** Payroll: runs (compute, validate, pay, exports), variable elements, my payslips. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'runs' },
  { path: 'runs', loadComponent: () => import('./runs').then((m) => m.PayrollRuns) },
  { path: 'runs/:id', loadComponent: () => import('./run-detail').then((m) => m.PayrollRunDetail) },
  { path: 'payslips', loadComponent: () => import('./my-payslips').then((m) => m.MyPayslips) },
];

export const PAY_TABS = ['runs', 'payslips'];

export type Row = Record<string, unknown>;
