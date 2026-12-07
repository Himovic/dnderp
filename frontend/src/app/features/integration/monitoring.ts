import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { INT_STYLES, INT_TABS, Row, at } from './integration.routes';

/** Health of the interfaces (24 h volume, errors, backlog, latency, silence) and of the API clients. */
@Component({
  selector: 'erp-int-monitoring',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, SimpleTable, StatusChip, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="integration" prefix="int" [tabs]="tabs" />
    <erp-page-header [title]="'int.monitoring' | translate" icon="monitor_heart" [subtitle]="'int.monitoringHint' | translate">
      <button mat-stroked-button (click)="run()" data-testid="int-run"><mat-icon>play_arrow</mat-icon>{{ 'int.runNow' | translate }}</button>
    </erp-page-header>
    @if (board(); as b) {
      <div class="stats">
        <div class="stat erp-card" [class.ko]="num(b['openIncidents']) > 0" [class.ok]="num(b['openIncidents']) === 0">
          <span class="v" data-testid="int-open-incidents">{{ b['openIncidents'] }}</span><span class="l">{{ 'int.openIncidents' | translate }}</span>
        </div>
        <div class="stat erp-card" [class.warn]="num(b['backlog']) > 0">
          <span class="v" data-testid="int-backlog">{{ b['backlog'] }}</span><span class="l">{{ 'int.backlog' | translate }}</span>
        </div>
        <div class="stat erp-card" [class.ko]="num(b['dead']) > 0">
          <span class="v" data-testid="int-dead">{{ b['dead'] }}</span><span class="l">{{ 'int.deadMessages' | translate }}</span>
        </div>
        <div class="stat erp-card">
          <span class="v">{{ interfaces().length }}</span><span class="l">{{ 'int.interfaces' | translate }}</span>
        </div>
      </div>
      <h3>{{ 'int.interfaces' | translate }}</h3>
      <table class="simple erp-card" data-testid="int-health">
        <thead><tr>
          <th>{{ 'int.code' | translate }}</th><th>{{ 'int.name' | translate }}</th><th>{{ 'int.direction' | translate }}</th>
          <th>{{ 'int.health' | translate }}</th><th class="num">{{ 'int.messages24h' | translate }}</th>
          <th class="num">{{ 'int.errorRate' | translate }}</th><th class="num">{{ 'int.backlog' | translate }}</th>
          <th class="num">{{ 'int.latency' | translate }}</th><th>{{ 'int.lastMessage' | translate }}</th>
        </tr></thead>
        <tbody>
          @for (i of interfaces(); track i['id']) {
            <tr class="clickable" (click)="open(i)" [attr.data-testid]="'int-health-' + i['code']">
              <td>{{ i['code'] }}</td><td>{{ i['name'] }}</td><td>{{ 'int.dir.' + i['direction'] | translate }} · {{ i['mode'] }}</td>
              <td>
                @if (i['status'] !== 'ACTIVE') { <erp-status [status]="i['status']" [label]="'int.status.' + i['status'] | translate" /> }
                @else { <erp-status [status]="i['health']" [label]="'int.healthLevel.' + i['health'] | translate" /> }
              </td>
              <td class="num">{{ i['messages_24h'] }}</td>
              <td class="num">{{ i['error_rate'] === null ? '—' : i['error_rate'] + ' %' }}</td>
              <td class="num">{{ i['backlog'] }}</td>
              <td class="num">{{ i['latency_seconds'] === null ? '—' : i['latency_seconds'] + ' s' }}</td>
              <td>{{ time(i['last_message_at']) }}</td>
            </tr>
          }
        </tbody>
      </table>
      <h3>{{ 'int.apiClients' | translate }}</h3>
      <erp-simple-table [columns]="clientColumns" [rows]="clients()" testId="int-client-health" />
    }
  `,
  styles: INT_STYLES + ` table.simple { width: 100%; border-collapse: collapse; margin-bottom: 16px; overflow: hidden; }
    table.simple th, table.simple td { padding: 8px 10px; text-align: start; border-bottom: 1px solid var(--mat-sys-outline-variant); }
    table.simple th { font-size: 11px; font-weight: 500; text-transform: uppercase; letter-spacing: .04em;
      color: var(--mat-sys-on-surface-variant); background: var(--mat-sys-surface-container); }
    table.simple .num { text-align: end; } tr.clickable { cursor: pointer; }`,
})
export class IntegrationMonitoring {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly tabs = INT_TABS;
  protected readonly board = signal<Row | null>(null);
  protected readonly interfaces = computed(() => (this.board()?.['interfaces'] as Row[]) ?? []);
  protected readonly clients = computed(() => (this.board()?.['apiClients'] as Row[]) ?? []);
  protected readonly time = at;
  protected readonly clientColumns: SimpleColumn<Row>[] = [
    { key: 'client', label: 'int.clientId', value: (r) => r['client_id'] },
    { key: 'name', label: 'int.name', value: (r) => r['name'] },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('int.clientStatus.' + r['status']) },
    { key: 'calls', label: 'int.calls24h', value: (r) => r['calls_24h'] },
    { key: 'errors', label: 'int.errors24h', value: (r) => r['errors_24h'] },
    { key: 'avg', label: 'int.avgMs', value: (r) => r['avg_ms'] ?? '—' },
    { key: 'expires', label: 'int.expiresAt', value: (r) => at(r['expires_at']).substring(0, 10) },
    { key: 'last', label: 'int.lastUsed', value: (r) => at(r['last_used_at']) },
  ];

  constructor() {
    this.load();
  }

  num(v: unknown): number {
    return Number(v ?? 0);
  }

  load(): void {
    this.api.get<Row>('integration/monitoring').subscribe({ next: (b) => this.board.set(b), error: (e) => this.notify.error(e) });
  }

  run(): void {
    this.api.post<Row>('integration/monitoring/run').subscribe({
      next: () => {
        this.notify.ok('int.ran');
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }

  open(i: Row): void {
    this.router.navigate(['/integration/messages'], { queryParams: { interface: i['code'] } });
  }
}
