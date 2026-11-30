import { Routes } from '@angular/router';

/** Treasury: bank accounts, payment orders (double signature), statements and reconciliation, forecast. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'payments' },
  { path: 'accounts', loadComponent: () => import('./bank-accounts').then((m) => m.BankAccounts) },
  { path: 'payments', loadComponent: () => import('./payments').then((m) => m.Payments) },
  { path: 'payments/:id', loadComponent: () => import('./payment-order').then((m) => m.PaymentOrder) },
  { path: 'reconciliation', loadComponent: () => import('./reconciliation').then((m) => m.Reconciliation) },
  { path: 'forecast', loadComponent: () => import('./forecast').then((m) => m.Forecast) },
];

export const TRS_TABS = ['payments', 'reconciliation', 'forecast', 'accounts'];

export interface BankAccount {
  id: string;
  code: string;
  bank_name: string;
  rib: string;
  currency: string;
  gl_account: string;
}
