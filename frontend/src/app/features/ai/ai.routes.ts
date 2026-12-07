import { Routes } from '@angular/router';

/**
 * AI assistant: forecasts and anomalies of a KPI, fields of a supplier invoice read from its PDF. Everything is a
 * proposal accepted or rejected by an authorised user; an accepted forecast becomes a KPI target change request
 * validated by another user (BI four eyes).
 */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'assistant' },
  { path: 'assistant', loadComponent: () => import('./assistant').then((m) => m.AiAssistant) },
  { path: 'suggestions', loadComponent: () => import('./suggestions').then((m) => m.AiSuggestions) },
  { path: 'suggestions/:id', loadComponent: () => import('./suggestion-detail').then((m) => m.SuggestionDetail) },
];

export const AI_TABS = ['assistant', 'suggestions'];

export type Row = Record<string, unknown>;

export interface ChartPoint { x: number; y: number }

/** Scales series to an SVG box: returns a projector of (index, value) on the common min/max of every value. */
export function projector(all: number[], count: number, width: number, height: number, pad = 24): (i: number, v: number) => ChartPoint {
  const nums = all.filter((v) => Number.isFinite(v));
  const min = nums.length ? Math.min(...nums) : 0;
  const max = nums.length ? Math.max(...nums) : 1;
  const span = max - min || 1;
  const step = count > 1 ? (width - 2 * pad) / (count - 1) : 0;
  return (i, v) => ({ x: pad + i * step, y: height - pad - ((v - min) / span) * (height - 2 * pad) });
}

export function path(points: ChartPoint[]): string {
  return points.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
}

export const AI_STYLES = `.row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 0 0 16px; }
  .row input, .row select, .row textarea { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant);
    background: transparent; color: inherit; min-width: 120px; }
  .grow { flex: 1; min-width: 220px; } h3 { margin: 16px 0 8px; font-size: 15px; } .muted { color: var(--mat-sys-on-surface-variant); }
  .cols { display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 16px; }
  .panel { padding: 16px; display: flex; flex-direction: column; gap: 10px; }
  .panel h2 { margin: 0; font-size: 16px; display: flex; gap: 8px; align-items: center; }
  .panel label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: var(--mat-sys-on-surface-variant); }
  .panel input, .panel select { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant); background: transparent;
    color: var(--mat-sys-on-surface); font-size: 14px; }
  .actions { display: flex; gap: 8px; flex-wrap: wrap; }
  .chart { width: 100%; height: 240px; } .chart .hist { stroke: var(--mat-sys-primary); }
  .chart .fc { stroke: var(--erp-warning); stroke-dasharray: 6 4; } .chart .band { fill: var(--erp-warning-bg); opacity: .8; }
  .chart .anomaly { fill: var(--erp-danger); } .chart .target { stroke: var(--erp-success); stroke-dasharray: 2 3; }
  .chart text { font-size: 10px; fill: var(--mat-sys-on-surface-variant); }
  .legend { display: flex; gap: 16px; font-size: 12px; } .legend span::before { content: ''; display: inline-block; width: 14px;
    height: 3px; margin-inline-end: 6px; vertical-align: middle; background: currentColor; }
  .legend .h { color: var(--mat-sys-primary); } .legend .f { color: var(--erp-warning); } .legend .a { color: var(--erp-danger); }
  .legend .t { color: var(--erp-success); }`;
