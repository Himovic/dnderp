import { Routes } from '@angular/router';

/** Maintenance (GMAO): dashboard, requests, work orders, equipment tree, preventive plans, contracts, stops, reliability and costs. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: 'dashboard', loadComponent: () => import('./dashboard').then((m) => m.MaintenanceDashboard) },
  { path: 'requests', loadComponent: () => import('./requests').then((m) => m.Requests) },
  { path: 'workorders', loadComponent: () => import('./workorders').then((m) => m.WorkOrders) },
  { path: 'workorders/:id', loadComponent: () => import('./workorder-detail').then((m) => m.WorkOrderDetail) },
  { path: 'equipment', loadComponent: () => import('./equipment').then((m) => m.Equipment) },
  { path: 'plans', loadComponent: () => import('./plans').then((m) => m.MaintenancePlans) },
  { path: 'contracts', loadComponent: () => import('./contracts').then((m) => m.Contracts) },
  { path: 'stops', loadComponent: () => import('./stops').then((m) => m.Stops) },
];

export const MNT_TABS = ['dashboard', 'requests', 'workorders', 'equipment', 'plans', 'contracts', 'stops'];

export type Row = Record<string, unknown>;
