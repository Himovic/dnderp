import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { PAY_TABS, Row } from './payroll.routes';

/** Payroll run: payslips, M/M-1 variation, validation (PCI 2), transfer by treasury, exports. */
@Component({
  selector: 'erp-payroll-run',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, SimpleTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="payroll" prefix="pay" [tabs]="tabs" />
    @if (r(); as r) {
      <erp-page-header [title]="r['number'] + ' — ' + period(r)" icon="request_quote">
        <erp-status data-testid="pay-status" [status]="r['status']" [label]="'pay.status.' + r['status'] | translate" />
      </erp-page-header>
      <div class="facts">
        <div class="erp-card"><span>{{ 'pay.gross' | translate }}</span><strong data-testid="pay-gross">{{ money(r['gross_total']) }}</strong></div>
        <div class="erp-card"><span>CNAS</span><strong>{{ money(r['cnas_employee']) }} / {{ money(r['cnas_employer']) }}</strong></div>
        <div class="erp-card"><span>IRG</span><strong>{{ money(r['irg_total']) }}</strong></div>
        <div class="erp-card"><span>{{ 'pay.net' | translate }}</span><strong data-testid="pay-net">{{ money(r['net_total']) }}</strong></div>
        <div class="erp-card"><span>{{ 'pay.variation' | translate }}</span><strong data-testid="pay-variation">{{ r['variation_pct'] ?? '—' }} %</strong></div>
      </div>
      @if (r['status'] === 'COMPUTED') {
        <section class="erp-card row">
          <input class="grow" [(ngModel)]="justification" [placeholder]="'pay.justification' | translate" data-testid="pay-justification" />
          <button mat-flat-button (click)="post('validation', { justification: justification || null })" data-testid="pay-validate"><mat-icon>verified</mat-icon>{{ 'pay.validate' | translate }}</button>
        </section>
      }
      @if (r['status'] === 'VALIDATED') {
        <section class="erp-card row">
          <button mat-flat-button (click)="post('payment', {})" data-testid="pay-pay"><mat-icon>account_balance</mat-icon>{{ 'pay.pay' | translate }}</button>
        </section>
      }
      <section class="erp-card row">
        <button mat-stroked-button (click)="download('transfer-file')"><mat-icon>download</mat-icon>{{ 'pay.transferFile' | translate }}</button>
        <button mat-stroked-button (click)="download('cnas-declaration')"><mat-icon>download</mat-icon>{{ 'pay.cnas' | translate }}</button>
      </section>
      <erp-simple-table [columns]="columns" [rows]="$any(r['payslips'])" testId="payslips" />
    }
  `,
  styles: QUA_STYLES,
})
export class PayrollRunDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = PAY_TABS;
  protected readonly money = amount;
  protected readonly r = signal<Row | null>(null);
  protected justification = '';
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'm', label: 'hrm.matricule', value: (s) => s['matricule'] },
    { key: 'n', label: 'field.name', value: (s) => s['full_name'] },
    { key: 'base', label: 'hrm.salary', value: (s) => amount(s['base_salary']), numeric: true },
    { key: 'unpaid', label: 'pay.unpaidDays', value: (s) => s['unpaid_days'], numeric: true },
    { key: 'gross', label: 'pay.gross', value: (s) => amount(s['gross']), numeric: true },
    { key: 'cnas', label: 'CNAS', value: (s) => amount(s['cnas_employee']), numeric: true },
    { key: 'irg', label: 'IRG', value: (s) => amount(s['irg']), numeric: true },
    { key: 'net', label: 'pay.net', value: (s) => amount(s['net']), numeric: true },
  ];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`payroll/runs/${id}`).subscribe({ next: (r) => this.r.set(r), error: (e) => this.notify.error(e) }));
    });
  }

  protected period(r: Row): string {
    return String(r['period']).slice(0, 7);
  }

  post(action: string, body: Row): void {
    this.api.post<Row>(`payroll/runs/${this.id()}/${action}`, body).subscribe({ next: (r) => this.r.set(r),
      error: (e) => this.notify.error(e) });
  }

  download(kind: string): void {
    this.api.blob(`payroll/runs/${this.id()}/${kind}`).subscribe({
      next: (csv) => {
        const a = document.createElement('a');
        a.href = URL.createObjectURL(csv);
        a.download = `${kind}.csv`;
        a.click();
      },
      error: (e) => this.notify.error(e) });
  }
}
