import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { FIN_TABS, today, yearStart } from './fin-api';

type Row = Record<string, unknown>;
type ReportKind = 'trial' | 'ledger' | 'BALANCE_ASSETS' | 'BALANCE_LIABILITIES' | 'INCOME' | 'aged' | 'cash';

/** Financial reports: trial balance, general ledger, SCF statements, aged balance, cash flow. */
@Component({
  selector: 'erp-fin-reports',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, SimpleTable, FormsModule, MatButtonModule, MatButtonToggleModule, MatFormFieldModule, MatInputModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="finance" prefix="fin" [tabs]="tabs" />
    <h1>{{ 'fin.reports' | translate }}</h1>
    <mat-button-toggle-group [(ngModel)]="kind" data-testid="report-kind">
      @for (k of kinds; track k) {
        <mat-button-toggle [value]="k" [attr.data-testid]="'report-' + k">{{ 'fin.report.' + k | translate }}</mat-button-toggle>
      }
    </mat-button-toggle-group>
    <div class="filters">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.from' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="from" data-testid="report-from" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.to' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="to" data-testid="report-to" /></mat-form-field>
      @if (kind === 'trial' || kind === 'ledger') {
        <mat-form-field appearance="outline"><mat-label>{{ 'fin.account' | translate }}</mat-label>
          <input matInput [(ngModel)]="account" data-testid="report-account" /></mat-form-field>
      }
      <button mat-flat-button (click)="run()" data-testid="report-run">{{ 'fin.run' | translate }}</button>
    </div>
    <erp-simple-table [columns]="columns()" [rows]="rows()" testId="report-table" />
  `,
  styles: `.filters { display: flex; gap: 12px; align-items: center; margin-top: 12px; }`,
})
export class Reports {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = FIN_TABS;
  protected readonly kinds: ReportKind[] = ['trial', 'ledger', 'BALANCE_ASSETS', 'BALANCE_LIABILITIES', 'INCOME', 'aged',
    'cash'];
  protected kind: ReportKind = 'trial';
  protected from = yearStart();
  protected to = today();
  protected account = '';
  protected readonly rows = signal<Row[]>([]);
  protected readonly columns = signal<SimpleColumn<Row>[]>([]);

  private static cols(...defs: [string, string, boolean?][]): SimpleColumn<Row>[] {
    return defs.map(([key, label, numeric]) => ({ key, label, value: (r: Row) => r[key], numeric: !!numeric }));
  }

  run(): void {
    const companyId = this.company.current()?.id;
    const range = { companyId, from: this.from, to: this.to };
    let path: string;
    let query: Record<string, string | undefined>;
    let cols: SimpleColumn<Row>[];
    switch (this.kind) {
      case 'trial':
        path = 'finance/reports/trial-balance';
        query = { ...range, prefix: this.account };
        cols = Reports.cols(['account', 'fin.account'], ['label', 'fin.label'], ['debit', 'fin.debit', true],
          ['credit', 'fin.credit', true], ['balance', 'fin.balance', true]);
        break;
      case 'ledger':
        path = 'finance/reports/general-ledger';
        query = { ...range, account: this.account };
        cols = Reports.cols(['date', 'fin.date'], ['entryNumber', 'fin.number'], ['journal', 'fin.journal'],
          ['description', 'fin.description'], ['debit', 'fin.debit', true], ['credit', 'fin.credit', true],
          ['runningBalance', 'fin.balance', true], ['lettering', 'fin.lettering']);
        break;
      case 'aged':
        path = 'finance/reports/aged-balance';
        query = { companyId, auxiliary: 'CUSTOMER', asOf: this.to };
        cols = [
          { key: 'partnerName', label: 'fin.partner', value: (r) => r['partnerName'] },
          { key: 'buckets', label: 'fin.buckets', value: (r) => Object.entries((r['buckets'] ?? {}) as Row)
            .map(([k, v]) => `${k}: ${v}`).join(' · ') },
          { key: 'total', label: 'fin.balance', value: (r) => r['total'], numeric: true },
        ];
        break;
      case 'cash':
        path = 'finance/reports/cash-flow';
        query = range;
        cols = Reports.cols(['counterpart_class', 'fin.class'], ['cash_movement', 'fin.amount', true]);
        break;
      default:
        path = 'finance/reports/statement';
        query = { ...range, report: this.kind };
        cols = Reports.cols(['code', 'fin.code'], ['label', 'fin.label'], ['amount', 'fin.amount', true]);
    }
    this.api.get<Row[]>(path, query).subscribe({
      next: (r) => { this.columns.set(cols); this.rows.set(r); },
      error: (e) => this.notify.error(e),
    });
  }
}
