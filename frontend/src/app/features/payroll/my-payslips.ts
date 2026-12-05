import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { PAY_TABS, Row } from './payroll.routes';

/** Self-service: my validated payslips and their lines. */
@Component({
  selector: 'erp-my-payslips',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, SimpleTable, TranslatePipe],
  template: `
    <erp-tab-nav base="payroll" prefix="pay" [tabs]="tabs" />
    <erp-page-header [title]="'pay.payslips' | translate" icon="receipt_long" />
    <erp-simple-table [columns]="columns" [rows]="slips()" testId="my-payslips" [clickable]="true" (rowClick)="open($event)" />
    @if (slip(); as s) {
      <h2>{{ s['full_name'] }} — {{ s['period'] }}</h2>
      <erp-simple-table [columns]="lineColumns" [rows]="$any(s['lines'])" testId="payslip-lines" />
    }
  `,
})
export class MyPayslips {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = PAY_TABS;
  protected readonly slips = signal<Row[]>([]);
  protected readonly slip = signal<Row | null>(null);
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'p', label: 'pay.period', value: (s) => String(s['period']).slice(0, 7) },
    { key: 'g', label: 'pay.gross', value: (s) => amount(s['gross']), numeric: true },
    { key: 'n', label: 'pay.net', value: (s) => amount(s['net']), numeric: true },
  ];
  protected readonly lineColumns: SimpleColumn<Row>[] = [
    { key: 'l', label: 'field.name', value: (s) => s['label'] },
    { key: 'b', label: 'pay.base', value: (s) => s['base'] ?? '', numeric: true },
    { key: 'a', label: 'fin.amount', value: (s) => amount(s['amount']), numeric: true },
  ];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`payroll/companies/${c.id}/my-payslips`).subscribe({
          next: (s) => this.slips.set(s), error: (e) => this.notify.error(e) }));
      }
    });
  }

  open(s: Row): void {
    this.api.get<Row>(`payroll/payslips/${s['id']}`).subscribe({ next: (x) => this.slip.set(x), error: (e) => this.notify.error(e) });
  }
}
