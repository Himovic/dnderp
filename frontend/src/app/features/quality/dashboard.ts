import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { KpiCard } from '../../shared/kpi-card';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { QUA_TABS, Row } from './quality.routes';

/** Quality indicators (30 days): conformity rate, NC, CAPA, audits, HACCP. */
@Component({
  selector: 'erp-quality-dashboard',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, KpiCard, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    <erp-page-header [title]="'qua.dashboard' | translate" icon="verified" [subtitle]="'qua.dashboardHint' | translate" />
    @if (k(); as k) {
      <div class="grid" data-testid="qua-kpis">
        <erp-kpi-card icon="fact_check" [label]="'qua.kpi.conformity' | translate" [value]="k['conformity_rate'] !== null ? k['conformity_rate'] + ' %' : '—'"
          [hint]="k['inspections_decided'] + ' ' + ('qua.kpi.decided' | translate)" tone="ok" link="/quality/inspections" />
        <erp-kpi-card icon="pending_actions" [label]="'qua.kpi.openInspections' | translate" [value]="$any(k['inspections_open'])" tone="info" link="/quality/inspections" />
        <erp-kpi-card icon="report" [label]="'qua.kpi.ncOpen' | translate" [value]="$any(k['nc_open'])"
          [hint]="k['nc_declared'] + ' ' + ('qua.kpi.declared' | translate)" tone="warn" link="/quality/nonconformities" />
        <erp-kpi-card icon="build_circle" [label]="'qua.kpi.capaOpen' | translate" [value]="$any(k['capa_open'])"
          [hint]="k['capa_actions_late'] + ' ' + ('qua.kpi.late' | translate)" [tone]="$any(k['capa_actions_late']) > 0 ? 'ko' : 'info'" link="/quality/capas" />
        <erp-kpi-card icon="event_available" [label]="'qua.kpi.effectiveness' | translate" [value]="$any(k['capa_effectiveness_due'])" tone="warn" link="/quality/capas" />
        <erp-kpi-card icon="policy" [label]="'qua.kpi.findings' | translate" [value]="$any(k['audit_findings_open'])" tone="info" link="/quality/audits" />
        <erp-kpi-card icon="thermostat" [label]="'qua.kpi.haccpDeviations' | translate" [value]="$any(k['haccp_deviations'])"
          [hint]="k['haccp_records'] + ' ' + ('qua.kpi.records' | translate)" [tone]="$any(k['haccp_deviations']) > 0 ? 'ko' : 'ok'" link="/quality/haccp" />
        <erp-kpi-card icon="schedule" [label]="'qua.kpi.haccpLate' | translate" [value]="$any(k['haccp_late'])"
          [hint]="k['haccp_unverified'] + ' ' + ('qua.kpi.unverified' | translate)" [tone]="$any(k['haccp_late']) > 0 ? 'ko' : 'ok'" link="/quality/haccp" />
      </div>
    }
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 16px; }`,
})
export class QualityDashboard {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly k = signal<Row | null>(null);

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row>(`quality/companies/${c.id}/kpis`).subscribe({
          next: (k) => this.k.set(k), error: (e) => this.notify.error(e) }));
      }
    });
  }
}
