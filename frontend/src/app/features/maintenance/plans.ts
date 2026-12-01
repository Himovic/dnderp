import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { MNT_TABS, Row } from './maintenance.routes';

/** Preventive plans (calendar or counter) with their next due date / value; technicians' planning. */
@Component({
  selector: 'erp-maintenance-plans',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, SimpleTable, TranslatePipe],
  template: `
    <erp-tab-nav base="maintenance" prefix="mnt" [tabs]="tabs" />
    <erp-page-header [title]="'mnt.plans' | translate" icon="event_repeat" [subtitle]="'mnt.plansHint' | translate" />
    <erp-simple-table [columns]="columns" [rows]="plans()" testId="mnt-plans" />
    <h2>{{ 'mnt.planning' | translate }}</h2>
    <erp-simple-table [columns]="planningColumns" [rows]="planning()" testId="mnt-planning" />
  `,
})
export class MaintenancePlans {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = MNT_TABS;
  protected readonly plans = signal<Row[]>([]);
  protected readonly planning = signal<Row[]>([]);
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'code', label: 'field.code', value: (r) => r['code'] },
    { key: 'name', label: 'field.name', value: (r) => r['name'] },
    { key: 'equipment', label: 'mnt.equipment', value: (r) => r['equipment_code'] },
    { key: 'trigger', label: 'mnt.trigger', value: (r) => r['trigger_kind'] === 'CALENDAR' ? `${r['interval_days']} j`
      : `${r['interval_value']} (${r['counter_code']})` },
    { key: 'next', label: 'mnt.nextDue', value: (r) => r['next_due_date'] ?? `${r['next_due_value']} / ${r['counter_value']}` },
    { key: 'hours', label: 'mnt.hours', value: (r) => r['estimated_hours'], numeric: true },
  ];
  protected readonly planningColumns: SimpleColumn<Row>[] = [
    { key: 'date', label: 'field.date', value: (r) => r['work_date'] },
    { key: 'tech', label: 'mnt.technician', value: (r) => r['technician'] },
    { key: 'planned', label: 'mnt.hours', value: (r) => `${r['planned']} / ${r['capacity']}${r['overloaded'] ? ' ⚠' : ''}` },
    { key: 'wo', label: 'mnt.workorders', value: (r) => r['workorders'] },
  ];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => {
          this.api.get<Row[]>(`maintenance/companies/${c.id}/plans`).subscribe({ next: (p) => this.plans.set(p), error: (e) => this.notify.error(e) });
          this.api.get<Row[]>(`maintenance/companies/${c.id}/planning`).subscribe({ next: (p) => this.planning.set(p), error: () => undefined });
        });
      }
    });
  }
}
