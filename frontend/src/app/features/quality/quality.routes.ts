import { Routes } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';

/** Quality (Q2R): dashboard, inspections, non-conformities, CAPA, audits, HACCP, control plans, documents. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: 'dashboard', loadComponent: () => import('./dashboard').then((m) => m.QualityDashboard) },
  { path: 'inspections', loadComponent: () => import('./inspections').then((m) => m.Inspections) },
  { path: 'inspections/:id', loadComponent: () => import('./inspection-detail').then((m) => m.InspectionDetail) },
  { path: 'nonconformities', loadComponent: () => import('./nonconformities').then((m) => m.NonConformities) },
  { path: 'nonconformities/:id', loadComponent: () => import('./nonconformity-detail').then((m) => m.NonConformityDetail) },
  { path: 'capas', loadComponent: () => import('./capas').then((m) => m.Capas) },
  { path: 'capas/:id', loadComponent: () => import('./capa-detail').then((m) => m.CapaDetail) },
  { path: 'audits', loadComponent: () => import('./audits').then((m) => m.Audits) },
  { path: 'audits/:id', loadComponent: () => import('./audit-detail').then((m) => m.AuditDetail) },
  { path: 'haccp', loadComponent: () => import('./haccp').then((m) => m.Haccp) },
  { path: 'plans', loadComponent: () => import('./plans').then((m) => m.Plans) },
  { path: 'documents', loadComponent: () => import('./documents').then((m) => m.QualityDocuments) },
];

export const QUA_TABS = ['dashboard', 'inspections', 'nonconformities', 'capas', 'audits', 'haccp', 'plans', 'documents'];

export type Row = Record<string, unknown>;

/** Shared look of the quality forms. */
export const QUA_STYLES = `.row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 0 0 16px; }
  .row input, .row select, .row textarea { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant);
    background: transparent; color: inherit; min-width: 120px; }
  .row textarea { min-width: 320px; min-height: 60px; } .grow { flex: 1; min-width: 220px; }
  .lines { width: 100%; border-collapse: collapse; margin-bottom: 16px; }
  .lines th, .lines td { padding: 6px 8px; text-align: start; border-bottom: 1px solid var(--mat-sys-outline-variant); }
  .lines input, .lines select { padding: 6px; border-radius: 6px; border: 1px solid var(--mat-sys-outline-variant);
    background: transparent; color: inherit; width: 110px; }
  .ko { color: var(--mat-sys-error); font-weight: 600; } .ok { color: #2e7d32; font-weight: 600; }
  .facts { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 12px; margin-bottom: 16px; }
  .facts > div { padding: 12px 16px; } .facts span { display: block; font-size: 12px; opacity: .7; }`;

/** Lot id of a lot number in the current company (inventory lot search). */
export async function findLot(api: ApiClient, companyId: string | undefined, lotNumber: string): Promise<string | null> {
  const n = lotNumber?.trim();
  if (!n || !companyId) {
    return null;
  }
  const page = await firstValueFrom(api.get<Page<Row>>(`inventory/companies/${companyId}/lots`, { q: n, size: 50 }));
  return (page.content.find((l) => l['lot_number'] === n)?.['id'] as string) ?? null;
}
