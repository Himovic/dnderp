import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { KpiCard } from '../../shared/kpi-card';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { HR_TABS, Row } from './hr.routes';

/** HR reporting (RH-135): headcount, turnover, absenteeism, training; authorisations to renew. */
@Component({
  selector: 'erp-hr-overview',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, KpiCard, SimpleTable, TranslatePipe],
  template: `
    <erp-tab-nav base="hr" prefix="hrm" [tabs]="tabs" />
    <erp-page-header [title]="'hrm.overview' | translate" icon="badge" [subtitle]="'hrm.overviewHint' | translate" />
    @if (r(); as r) {
      <div class="grid" data-testid="hr-kpis">
        <erp-kpi-card icon="groups" [label]="'hrm.kpi.headcount' | translate" [value]="$any(r['headcount'])" tone="info" link="/hr/employees" />
        <erp-kpi-card icon="person_add" [label]="'hrm.kpi.hires' | translate" [value]="$any(r['hires'])" tone="ok" />
        <erp-kpi-card icon="logout" [label]="'hrm.kpi.turnover' | translate" [value]="r['turnover_pct'] !== null ? r['turnover_pct'] + ' %' : '—'" tone="warn" />
        <erp-kpi-card icon="sick" [label]="'hrm.kpi.absenteeism' | translate" [value]="r['absenteeism_pct'] !== null ? r['absenteeism_pct'] + ' %' : '—'" tone="warn" />
        <erp-kpi-card icon="beach_access" [label]="'hrm.kpi.leave' | translate" [value]="$any(r['leave_days_taken'])" tone="info" link="/hr/leave" />
        <erp-kpi-card icon="school" [label]="'hrm.kpi.training' | translate" [value]="r['training_hours'] + ' h'"
          [hint]="money(r['training_cost']) + ' DA'" tone="ok" link="/hr/training" />
        <erp-kpi-card icon="gpp_maybe" [label]="'hrm.kpi.expired' | translate" [value]="$any(r['authorizations_expired'])"
          [tone]="$any(r['authorizations_expired']) > 0 ? 'ko' : 'ok'" />
      </div>
      <h2>{{ 'hrm.byUnit' | translate }}</h2>
      <erp-simple-table [columns]="unitColumns" [rows]="$any(r['by_unit'])" testId="hr-units" />
    }
    <h2>{{ 'hrm.expiring' | translate }}</h2>
    <erp-simple-table [columns]="expColumns" [rows]="expiring()" testId="hr-expiring" />
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 16px; margin-bottom: 16px; }`,
})
export class HrOverview {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = HR_TABS;
  protected readonly money = amount;
  protected readonly r = signal<Row | null>(null);
  protected readonly expiring = signal<Row[]>([]);
  protected readonly unitColumns: SimpleColumn<Row>[] = [
    { key: 'code', label: 'field.code', value: (u) => u['code'] },
    { key: 'name', label: 'field.name', value: (u) => u['name'] },
    { key: 'hc', label: 'hrm.kpi.headcount', value: (u) => u['headcount'], numeric: true },
    { key: 'base', label: 'hrm.payrollBase', value: (u) => amount(u['payroll_base']), numeric: true },
  ];
  protected readonly expColumns: SimpleColumn<Row>[] = [
    { key: 'm', label: 'hrm.matricule', value: (u) => u['matricule'] },
    { key: 'n', label: 'field.name', value: (u) => `${u['first_name']} ${u['last_name']}` },
    { key: 's', label: 'hrm.skill', value: (u) => u['name'] },
    { key: 'e', label: 'hrm.expires', value: (u) => u['expires_on'] },
  ];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => {
          this.api.get<Row>(`hr/companies/${c.id}/report`).subscribe({ next: (r) => this.r.set(r), error: (e) => this.notify.error(e) });
          this.api.get<Row[]>(`hr/companies/${c.id}/authorizations/expiring`, { days: 90 }).subscribe({
            next: (r) => this.expiring.set(r), error: () => undefined });
        });
      }
    });
  }
}
