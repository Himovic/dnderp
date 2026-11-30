import { Routes } from '@angular/router';

/** Procure-to-pay: requisitions, consultations, orders, receipts, invoices, alerts. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'requisitions' },
  { path: 'requisitions', loadComponent: () => import('./requisitions').then((m) => m.Requisitions) },
  { path: 'requisitions/new', loadComponent: () => import('./requisition-form').then((m) => m.RequisitionForm) },
  { path: 'requisitions/:id', loadComponent: () => import('./requisition-detail').then((m) => m.RequisitionDetail) },
  { path: 'rfqs/:id', loadComponent: () => import('./rfq-detail').then((m) => m.RfqDetail) },
  { path: 'orders', loadComponent: () => import('./orders').then((m) => m.Orders) },
  { path: 'orders/:id', loadComponent: () => import('./order-detail').then((m) => m.OrderDetail) },
  { path: 'invoices', loadComponent: () => import('./invoices').then((m) => m.Invoices) },
  { path: 'invoices/:id', loadComponent: () => import('./invoice-detail').then((m) => m.InvoiceDetail) },
  { path: 'alerts', loadComponent: () => import('./alerts').then((m) => m.Alerts) },
];

export const PUR_TABS = ['requisitions', 'orders', 'invoices', 'alerts'];

export type Row = Record<string, unknown>;
