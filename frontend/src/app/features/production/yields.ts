import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { PRD_TABS, Row } from './production.routes';

/** Yield analysis of closed orders: actual vs standard yield and cost variance (SCE-026). */
@Component({
  selector: 'erp-yields',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, SimpleTable, TranslatePipe],
  template: `
    <erp-tab-nav base="production" prefix="prd" [tabs]="tabs" />
    <erp-page-header [title]="'prd.yields' | translate" icon="analytics" [subtitle]="'prd.yieldsHint' | translate" />
    <erp-simple-table [columns]="columns" [rows]="rows()" testId="yields" />
  `,
})
export class Yields {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = PRD_TABS;
  protected readonly rows = signal<Row[]>([]);
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] },
    { key: 'item', label: 'pur.item', value: (r) => r['item_code'] },
    { key: 'input', label: 'prd.input', value: (r) => qty(r['input_weight']) },
    { key: 'output', label: 'prd.output', value: (r) => qty(r['output_weight']) },
    { key: 'yield', label: 'prd.yield', value: (r) => `${qty(r['yield_pct'])} %` },
    { key: 'std', label: 'prd.standard', value: (r) => `${qty(r['standard_yield_pct'])} %` },
    { key: 'gap', label: 'prd.gap', value: (r) => qty(r['yield_gap']) },
    { key: 'variance', label: 'prd.variance', value: (r) => r['variance'], numeric: true },
  ];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`production/companies/${c.id}/yields`).subscribe({
          next: (r) => this.rows.set(r), error: (e) => this.notify.error(e) }));
      }
    });
  }
}
