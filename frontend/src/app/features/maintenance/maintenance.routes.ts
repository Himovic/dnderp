import { Routes } from '@angular/router';

/** Maintenance (GMAO): dashboard, requests, work orders, equipment tree, preventive plans, reliability and costs. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: 'dashboard', loadComponent: () => import('./dashboard').then((m) => m.MaintenanceDashboard) },
  { path: 'requests', loadComponent: () => import('./requests').then((m) => m.Requests) },
  { path: 'workorders', loadComponent: () => import('./workorders').then((m) => m.WorkOrders) },
  { path: 'workorders/:id', loadComponent: () => import('./workorder-detail').then((m) => m.WorkOrderDetail) },
  { path: 'equipment', loadComponent: () => import('./equipment').then((m) => m.Equipment) },
  { path: 'plans', loadComponent: () => import('./plans').then((m) => m.MaintenancePlans) },
];

export const MNT_TABS = ['dashboard', 'requests', 'workorders', 'equipment', 'plans'];

export type Row = Record<string, unknown>;
