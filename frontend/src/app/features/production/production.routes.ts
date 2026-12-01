import { Routes } from '@angular/router';

/** Production: orders (launch, consumption, declarations, closing), BOMs, yields. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'orders' },
  { path: 'orders', loadComponent: () => import('./orders').then((m) => m.ProductionOrders) },
  { path: 'orders/:id', loadComponent: () => import('./order-detail').then((m) => m.ProductionOrderDetail) },
  { path: 'boms', loadComponent: () => import('./boms').then((m) => m.Boms) },
  { path: 'yields', loadComponent: () => import('./yields').then((m) => m.Yields) },
  { path: 'scales', loadComponent: () => import('./scales').then((m) => m.Scales) },
];

export const PRD_TABS = ['orders', 'boms', 'yields', 'scales'];

export type Row = Record<string, unknown>;
