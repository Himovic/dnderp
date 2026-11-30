import { Routes } from '@angular/router';

/** Master data: items, partners, logistics organisation, data governance. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'items' },
  { path: 'items', loadComponent: () => import('./items').then((m) => m.Items) },
  { path: 'items/new', loadComponent: () => import('./item-form').then((m) => m.ItemForm) },
  { path: 'items/:id', loadComponent: () => import('./item-form').then((m) => m.ItemForm) },
  { path: 'partners', loadComponent: () => import('./partners').then((m) => m.Partners) },
  { path: 'partners/new', loadComponent: () => import('./partner-form').then((m) => m.PartnerForm) },
  { path: 'partners/:id', loadComponent: () => import('./partner-form').then((m) => m.PartnerForm) },
  { path: 'logistics', loadComponent: () => import('./logistics').then((m) => m.Logistics) },
  { path: 'governance', loadComponent: () => import('./governance').then((m) => m.Governance) },
];
