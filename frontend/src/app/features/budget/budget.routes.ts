import { Routes } from '@angular/router';

/** Budgets: versions, budget vs actual, availability. */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./budget-page').then((m) => m.BudgetPage) },
];
