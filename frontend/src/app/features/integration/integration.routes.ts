import { Routes } from '@angular/router';

/**
 * Integration: health board, interface sheets (Annexe B, four eyes), message journal and replay console,
 * incidents, API clients (keys shown once, approval by another user, rotation, revocation, call log).
 */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'monitoring' },
  { path: 'monitoring', loadComponent: () => import('./monitoring').then((m) => m.IntegrationMonitoring) },
  { path: 'interfaces', loadComponent: () => import('./interfaces').then((m) => m.IntegrationInterfaces) },
  { path: 'messages', loadComponent: () => import('./messages').then((m) => m.IntegrationMessages) },
  { path: 'messages/:id', loadComponent: () => import('./message-detail').then((m) => m.MessageDetail) },
  { path: 'incidents', loadComponent: () => import('./incidents').then((m) => m.IntegrationIncidents) },
  { path: 'api-clients', loadComponent: () => import('./api-clients').then((m) => m.ApiClients) },
];

export const INT_TABS = ['monitoring', 'interfaces', 'messages', 'incidents', 'api-clients'];

export type Row = Record<string, unknown>;

/** Timestamp shown to the minute (or second) in local form. */
export function at(v: unknown, seconds = false): string {
  return v ? String(v).substring(0, seconds ? 19 : 16).replace('T', ' ') : '';
}

export const INT_STYLES = `.row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 0 0 16px; }
  .row input, .row select, .row textarea { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant);
    background: transparent; color: inherit; min-width: 120px; }
  .row textarea { min-width: 320px; min-height: 60px; } .grow { flex: 1; min-width: 220px; }
  .form { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 10px; padding: 16px; margin: 0 0 16px; }
  .form label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: var(--mat-sys-on-surface-variant); }
  .form input, .form select, .form textarea { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant);
    background: transparent; color: var(--mat-sys-on-surface); font-size: 14px; }
  .form .wide { grid-column: 1 / -1; } .form .actions { grid-column: 1 / -1; display: flex; gap: 8px; }
  .stats { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 12px; margin: 0 0 16px; }
  .stat { padding: 14px 16px; display: flex; flex-direction: column; gap: 4px; }
  .stat .v { font-size: 28px; font-weight: 600; } .stat .l { font-size: 12px; color: var(--mat-sys-on-surface-variant); }
  .stat.ko .v { color: var(--erp-danger); } .stat.warn .v { color: var(--erp-warning); } .stat.ok .v { color: var(--erp-success); }
  .key { font-family: monospace; padding: 10px 12px; border-radius: 8px; background: var(--erp-warning-bg); word-break: break-all; }
  pre.payload { white-space: pre-wrap; word-break: break-all; max-height: 260px; overflow: auto; margin: 0; padding: 12px;
    border-radius: 8px; background: var(--mat-sys-surface-container); font-size: 12px; }
  textarea.payload { width: 100%; min-height: 160px; font-family: monospace; font-size: 12px; padding: 8px; border-radius: 8px;
    border: 1px solid var(--mat-sys-outline-variant); background: transparent; color: inherit; box-sizing: border-box; }
  h3 { margin: 16px 0 8px; font-size: 15px; } .muted { color: var(--mat-sys-on-surface-variant); }
  .err { color: var(--erp-danger); white-space: pre-wrap; }`;
