import { Routes } from '@angular/router';

/** BI: dashboards by domain, KPI drill-down to the documents, alerts, KPI settings (four eyes), export log. */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'dashboards' },
  { path: 'dashboards', loadComponent: () => import('./dashboards').then((m) => m.BiDashboards) },
  { path: 'dashboards/:code', loadComponent: () => import('./dashboards').then((m) => m.BiDashboards) },
  { path: 'kpi/:code', loadComponent: () => import('./kpi-detail').then((m) => m.KpiDetail) },
  { path: 'alerts', loadComponent: () => import('./alerts').then((m) => m.BiAlerts) },
  { path: 'settings', loadComponent: () => import('./settings').then((m) => m.BiSettings) },
  { path: 'exports', loadComponent: () => import('./exports').then((m) => m.BiExports) },
];

export const BI_TABS = ['dashboards', 'alerts', 'settings', 'exports'];

export type Row = Record<string, unknown>;

/** Label of a KPI or dashboard row in the UI language. */
export function label(r: Row | null | undefined, lang: string): string {
  if (!r) {
    return '';
  }
  return String(r['label_' + lang] ?? r['label_fr'] ?? r['code'] ?? r['kpi_code'] ?? '');
}

/** Value formatted with its unit (amounts grouped, 2 decimals max). */
export function formatValue(value: unknown, unit: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  const n = Number(value);
  const digits = unit === 'AMOUNT' || unit === 'COUNT' ? 0 : 2;
  const text = Number.isFinite(n)
    ? n.toLocaleString('fr-FR', { maximumFractionDigits: digits, minimumFractionDigits: 0 })
    : String(value);
  switch (unit) {
    case 'AMOUNT': return `${text} DZD`;
    case 'PERCENT': return `${text} %`;
    case 'DAYS': return `${text} j`;
    case 'HOURS': return `${text} h`;
    case 'KG': return `${text} kg`;
    default: return text;
  }
}

/** Tone of a threshold level (OK / WARN / ALERT / NONE). */
export function tone(level: unknown): 'ok' | 'warn' | 'ko' | 'info' {
  return level === 'OK' ? 'ok' : level === 'WARN' ? 'warn' : level === 'ALERT' ? 'ko' : 'info';
}

/** First day of the month of a date, as ISO yyyy-MM-dd. */
export function monthStart(d = new Date()): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-01`;
}

export function today(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** Points of an SVG polyline for a series (sparkline / history). */
export function polyline(values: (number | null)[], width: number, height: number, pad = 4): string {
  const v = values.map((x) => (x === null || Number.isNaN(x) ? null : x));
  const nums = v.filter((x): x is number => x !== null);
  if (nums.length < 1) {
    return '';
  }
  const min = Math.min(...nums);
  const max = Math.max(...nums);
  const span = max - min || 1;
  const step = v.length > 1 ? (width - 2 * pad) / (v.length - 1) : 0;
  return v
    .map((x, i) => (x === null ? null : `${(pad + i * step).toFixed(1)},${(height - pad - ((x - min) / span) * (height - 2 * pad)).toFixed(1)}`))
    .filter((p) => p !== null)
    .join(' ');
}

/** Coordinates of the points of a polyline (markers, so that a single month is visible). */
export function dots(points: string): string[][] {
  return points.split(' ').filter((p) => !!p).map((p) => p.split(','));
}

export const BI_STYLES = `.row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 0 0 16px; }
  .row input, .row select, .row textarea { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant);
    background: transparent; color: inherit; min-width: 120px; }
  .row textarea { min-width: 320px; min-height: 60px; } .grow { flex: 1; min-width: 220px; }
  .lines { width: 100%; border-collapse: collapse; margin-bottom: 16px; }
  .lines th, .lines td { padding: 6px 8px; text-align: start; border-bottom: 1px solid var(--mat-sys-outline-variant); }
  .lines input, .lines select { padding: 6px; border-radius: 6px; border: 1px solid var(--mat-sys-outline-variant);
    background: transparent; color: inherit; width: 110px; }
  .lvl-ok { color: var(--erp-success); } .lvl-warn { color: var(--erp-warning); } .lvl-ko { color: var(--erp-danger); }
  .lvl-info { color: var(--mat-sys-on-surface-variant); }`;
