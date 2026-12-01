import { Routes } from '@angular/router';

/** Warehouse (WMS): tasks, pick lists with final control, GS1 labels, putaway rules and the mobile terminal. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'tasks' },
  { path: 'tasks', loadComponent: () => import('./tasks').then((m) => m.Tasks) },
  { path: 'picking', loadComponent: () => import('./pick-lists').then((m) => m.PickLists) },
  { path: 'picking/:id', loadComponent: () => import('./pick-detail').then((m) => m.PickDetail) },
  { path: 'labels', loadComponent: () => import('./labels').then((m) => m.Labels) },
  { path: 'mobile', loadComponent: () => import('./mobile').then((m) => m.Mobile) },
];

export const WMS_TABS = ['tasks', 'picking', 'labels', 'mobile'];

export type Row = Record<string, unknown>;
