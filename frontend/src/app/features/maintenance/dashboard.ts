import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { KpiCard } from '../../shared/kpi-card';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { MNT_TABS, Row } from './maintenance.routes';

/** Maintenance indicators: preventive on time, backlog, equipment down; MTBF / MTTR and costs (PCI 7). */
@Component({
  selector: 'erp-maintenance-dashboard',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, KpiCard, SimpleTable, TranslatePipe],
  template: `
    <erp-tab-nav base="maintenance" prefix="mnt" [tabs]="tabs" />
    <erp-page-header [title]="'mnt.dashboard' | translate" icon="build" [subtitle]="'mnt.dashboardHint' | translate" />
    @if (k(); as k) {
      <div class="grid" data-testid="mnt-kpis">
        <erp-kpi-card icon="event_available" [label]="'mnt.kpi.preventive' | translate"
          [value]="k['preventive_on_time_pct'] !== null ? k['preventive_on_time_pct'] + ' %' : '—'"
          [hint]="k['preventive_on_time'] + ' / ' + k['preventive_due']" tone="ok" link="/maintenance/workorders" />
        <erp-kpi-card icon="assignment" [label]="'mnt.kpi.open' | translate" [value]="$any(k['workorders_open'])" tone="info" link="/maintenance/workorders" />
        <erp-kpi-card icon="report_problem" [label]="'mnt.kpi.requests' | translate" [value]="$any(k['requests_open'])" tone="warn" link="/maintenance/requests" />
        <erp-kpi-card icon="power_off" [label]="'mnt.kpi.down' | translate" [value]="$any(k['equipment_down'])"
          [tone]="$any(k['equipment_down']) > 0 ? 'ko' : 'ok'" link="/maintenance/equipment" />
        <erp-kpi-card icon="fact_check" [label]="'mnt.kpi.acceptance' | translate" [value]="$any(k['acceptance_pending'])" tone="warn" />
        <erp-kpi-card icon="lock_clock" [label]="'mnt.kpi.closing' | translate" [value]="$any(k['closing_pending'])" tone="info" />
      </div>
    }
    @if (reliability().length) {
      <h2>{{ 'mnt.reliability' | translate }}</h2>
      <erp-simple-table [columns]="relColumns" [rows]="reliability()" testId="mnt-reliability" />
    }
    @if (costs().length) {
      <h2>{{ 'mnt.costs' | translate }}</h2>
      <erp-simple-table [columns]="costColumns" [rows]="costs()" testId="mnt-costs" />
    }
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 16px; margin-bottom: 16px; }`,
})
export class MaintenanceDashboard {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = MNT_TABS;
  protected readonly k = signal<Row | null>(null);
  protected readonly reliability = signal<Row[]>([]);
  protected readonly costs = signal<Row[]>([]);
  protected readonly relColumns: SimpleColumn<Row>[] = [
    { key: 'code', label: 'field.code', value: (r) => r['code'] },
    { key: 'name', label: 'field.name', value: (r) => r['name'] },
    { key: 'crit', label: 'mnt.criticality', value: (r) => r['criticality'] },
    { key: 'failures', label: 'mnt.failures', value: (r) => r['failures'], numeric: true },
    { key: 'down', label: 'mnt.downtime', value: (r) => r['downtime_hours'], numeric: true },
    { key: 'mttr', label: 'MTTR (h)', value: (r) => r['mttr_hours'] ?? '—', numeric: true },
    { key: 'mtbf', label: 'MTBF (h)', value: (r) => r['mtbf_hours'] ?? '—', numeric: true },
    { key: 'avail', label: 'mnt.availability', value: (r) => `${r['availability_pct']} %`, numeric: true },
  ];
  protected readonly costColumns: SimpleColumn<Row>[] = [
    { key: 'code', label: 'field.code', value: (r) => r['code'] },
    { key: 'cc', label: 'fin.costCenter', value: (r) => r['cost_center'] },
    { key: 'wo', label: 'mnt.workorders2', value: (r) => r['workorders'], numeric: true },
    { key: 'hours', label: 'mnt.hours', value: (r) => r['hours'], numeric: true },
    { key: 'labour', label: 'mnt.labour', value: (r) => amount(r['labour']), numeric: true },
    { key: 'parts', label: 'mnt.parts', value: (r) => amount(r['parts']), numeric: true },
    { key: 'external', label: 'mnt.external', value: (r) => amount(r['external']), numeric: true },
    { key: 'total', label: 'fin.amount', value: (r) => amount(r['total']), numeric: true },
  ];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => {
          this.api.get<Row>(`maintenance/companies/${c.id}/kpis`).subscribe({ next: (k) => this.k.set(k), error: (e) => this.notify.error(e) });
          this.api.get<Row[]>(`maintenance/companies/${c.id}/reliability`).subscribe({ next: (r) => this.reliability.set(r), error: () => undefined });
          this.api.get<Row[]>(`maintenance/companies/${c.id}/costs`).subscribe({ next: (r) => this.costs.set(r), error: () => undefined });
        });
      }
    });
  }
}
