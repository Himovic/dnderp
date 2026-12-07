import { Routes } from '@angular/router';

/** Inventory: stock positions, lots (quality status, traceability), expiry, transfers, counts, valuation. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'stock' },
  { path: 'stock', loadComponent: () => import('./stock').then((m) => m.Stock) },
  { path: 'lots', loadComponent: () => import('./lots').then((m) => m.Lots) },
  { path: 'lots/:id', loadComponent: () => import('./lot-detail').then((m) => m.LotDetail) },
  { path: 'expiry', loadComponent: () => import('./expiry').then((m) => m.Expiry) },
  { path: 'transfers', loadComponent: () => import('./transfers').then((m) => m.Transfers) },
  { path: 'transfers/:id', loadComponent: () => import('./transfer-detail').then((m) => m.TransferDetail) },
  { path: 'counts', loadComponent: () => import('./counts').then((m) => m.Counts) },
  { path: 'counts/:id', loadComponent: () => import('./count-detail').then((m) => m.CountDetail) },
  { path: 'valuation', loadComponent: () => import('./valuation').then((m) => m.Valuation) },
  { path: 'revaluations', loadComponent: () => import('./revaluations').then((m) => m.Revaluations) },
];

export const INV_TABS = ['stock', 'lots', 'expiry', 'transfers', 'counts', 'valuation', 'revaluations'];

export type Row = Record<string, unknown>;

/** Quantity with up to 3 decimals (pieces / kg). */
export function qty(v: unknown): string {
  if (v === null || v === undefined || v === '') {
    return '';
  }
  const n = Number(v);
  return Number.isNaN(n) ? String(v) : n.toLocaleString('fr-FR', { maximumFractionDigits: 3 });
}
