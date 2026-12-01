import { Routes } from '@angular/router';

/** Order-to-cash: orders (price, discount and credit controls), deliveries, invoices, collections, prices. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'orders' },
  { path: 'orders', loadComponent: () => import('./orders').then((m) => m.SalesOrdersPage) },
  { path: 'orders/new', loadComponent: () => import('./order-form').then((m) => m.OrderForm) },
  { path: 'orders/:id', loadComponent: () => import('./order-detail').then((m) => m.SalesOrderDetail) },
  { path: 'invoices', loadComponent: () => import('./invoices').then((m) => m.SalesInvoices) },
  { path: 'invoices/:id', loadComponent: () => import('./invoice-detail').then((m) => m.SalesInvoiceDetail) },
  { path: 'collections', loadComponent: () => import('./collections').then((m) => m.Collections) },
  { path: 'pricing', loadComponent: () => import('./pricing').then((m) => m.Pricing) },
];

export const SAL_TABS = ['orders', 'invoices', 'collections', 'pricing'];

export type Row = Record<string, unknown>;
