import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';

type Row = Record<string, unknown>;

@Component({
  selector: 'erp-tax-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <h1>{{ 'domain.tax' | translate }}</h1>
    <h2>{{ 'tax.definitions' | translate }}</h2>
    <erp-simple-table [columns]="columns" [rows]="definitions()" testId="tax-definitions" />
    <h2>{{ 'tax.g50' | translate }}</h2>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'tax.month' | translate }}</mat-label>
        <input matInput type="month" [(ngModel)]="month" data-testid="g50-month" /></mat-form-field>
      <button mat-flat-button (click)="prepare()" data-testid="g50-prepare">{{ 'tax.prepare' | translate }}</button>
      <button mat-stroked-button (click)="settle()" data-testid="g50-settle">{{ 'tax.settle' | translate }}</button>
    </div>
    <erp-simple-table [columns]="g50Columns" [rows]="g50()" testId="g50" />
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; }`,
})
export class TaxPage {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly definitions = signal<Row[]>([]);
  protected readonly g50 = signal<Row[]>([]);
  protected month = new Date().toISOString().substring(0, 7);
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'code', label: 'fin.code', value: (r) => r['code'] },
    { key: 'kind', label: 'tax.kind', value: (r) => r['kind'] },
    { key: 'label', label: 'fin.label', value: (r) => r['label_fr'] },
    { key: 'account', label: 'fin.account', value: (r) => r['account_number'] },
    { key: 'active', label: 'field.status', value: (r) => (r['active'] ? '✓' : '—') },
    { key: 'rates', label: 'tax.rates', value: (r) => TaxPage.rates(r['rates']) },
  ];
  protected readonly g50Columns: SimpleColumn<Row>[] = [
    { key: 'line', label: 'fin.label', value: (r) => r['line'] },
    { key: 'amount', label: 'fin.amount', value: (r) => r['amount'], numeric: true },
  ];

  private static rates(json: unknown): string {
    try {
      const list = JSON.parse(String(json ?? '[]')) as { validFrom: string; rate: number | null; brackets: unknown }[];
      return list.map((r) => `${r.validFrom}: ${r.rate ?? 'barème'}${r.rate !== null ? ' %' : ''}`).join(' · ');
    } catch {
      return '';
    }
  }

  constructor() {
    this.api.get<Row[]>('tax/definitions').subscribe({ next: (d) => this.definitions.set(d), error: (e) => this.notify.error(e) });
  }

  prepare(): void {
    this.api.post<Record<string, unknown>>('tax/g50', {}, { companyId: this.company.current()?.id, month: `${this.month}-01` })
      .subscribe({
        next: (g) => this.g50.set(Object.entries(g).map(([line, amount]) => ({ line, amount }))),
        error: (e) => this.notify.error(e),
      });
  }

  settle(): void {
    this.api.post('tax/g50/settle', {}, { companyId: this.company.current()?.id, month: `${this.month}-01` })
      .subscribe({ next: () => this.notify.ok('tax.settled'), error: (e) => this.notify.error(e) });
  }
}
