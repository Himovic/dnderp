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
import { TabNav } from '../../shared/tab-nav';
import { TRS_TABS } from './treasury.routes';

type Week = Record<string, unknown>;

/** Weekly cash forecast (due dates + manual lines) compared with actual bank movements. */
@Component({
  selector: 'erp-forecast',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="treasury" prefix="trs" [tabs]="tabs" />
    <h1>{{ 'trs.forecast' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.from' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="from" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.to' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="to" /></mat-form-field>
      <button mat-flat-button (click)="run()" data-testid="forecast-run">{{ 'fin.run' | translate }}</button>
    </div>
    <erp-simple-table [columns]="columns" [rows]="weeks()" testId="forecast-table" />
    <h2>{{ 'trs.manualLine' | translate }}</h2>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.date' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="lineDate" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.amount' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="lineAmount" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'trs.category' | translate }}</mat-label>
        <input matInput [(ngModel)]="category" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.label' | translate }}</mat-label>
        <input matInput [(ngModel)]="label" /></mat-form-field>
      <button mat-stroked-button (click)="addLine()">{{ 'common.add' | translate }}</button>
    </div>
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }`,
})
export class Forecast {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = TRS_TABS;
  protected readonly weeks = signal<Week[]>([]);
  protected from = new Date().toISOString().substring(0, 10);
  protected to = new Date(Date.now() + 90 * 86400000).toISOString().substring(0, 10);
  protected lineDate = this.from;
  protected lineAmount: number | null = null;
  protected category = 'PAYROLL';
  protected label = '';
  protected readonly columns: SimpleColumn<Week>[] = [
    { key: 'week', label: 'trs.week', value: (w) => w['week'] },
    { key: 'expectedReceipts', label: 'trs.receipts', value: (w) => w['expectedReceipts'], numeric: true },
    { key: 'expectedPayments', label: 'trs.disbursements', value: (w) => w['expectedPayments'], numeric: true },
    { key: 'manual', label: 'trs.manual', value: (w) => w['manual'], numeric: true },
    { key: 'forecastNet', label: 'trs.forecastNet', value: (w) => w['forecastNet'], numeric: true },
    { key: 'actualNet', label: 'trs.actualNet', value: (w) => w['actualNet'], numeric: true },
  ];

  run(): void {
    this.api.get<Week[]>(`treasury/companies/${this.company.current()?.id}/forecast`, { from: this.from, to: this.to })
      .subscribe({ next: (w) => this.weeks.set(w), error: (e) => this.notify.error(e) });
  }

  addLine(): void {
    this.api.post(`treasury/companies/${this.company.current()?.id}/forecast-lines`,
      { date: this.lineDate, amount: this.lineAmount, category: this.category, label: this.label })
      .subscribe({ next: () => { this.notify.ok('common.saved'); this.run(); }, error: (e) => this.notify.error(e) });
  }
}
