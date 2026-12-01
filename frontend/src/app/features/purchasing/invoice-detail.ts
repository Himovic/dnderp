import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { StatusChip } from '../../shared/status-chip';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

/** Supplier invoice: three-way match result, exception treatment and BAP by another user. */
@Component({
  selector: 'erp-invoice-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusChip, TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    @if (inv(); as i) {
      <h1>{{ i['number'] }} — {{ i['supplier_number'] }}</h1>
      <p><erp-status data-testid="invoice-status" [status]="i['status']" [label]="'pur.status.' + i['status'] | translate" /> ·
        <erp-status data-testid="invoice-match" [status]="i['match_status']" [label]="'pur.match.' + i['match_status'] | translate" /> ·
        {{ 'pur.maxDeviation' | translate }} {{ i['max_deviation_pct'] }} % ·
        {{ 'fin.amount' | translate }} <span data-testid="invoice-gross">{{ fmt(i['gross']) }}</span></p>
      @if (i['match_details']) { <pre class="details" data-testid="match-details">{{ i['match_details'] }}</pre> }
      @if (i['exception_approved_by']) {
        <p data-testid="exception-accepted">{{ 'pur.exceptionAccepted' | translate }} {{ i['exception_approved_by'] }} — {{ i['exception_reason'] }}</p>
      }
      <erp-simple-table [columns]="columns" [rows]="lines()" testId="invoice-lines" />
      @if (i['status'] === 'RECORDED') {
        <div class="actions">
          @if (i['match_status'] === 'EXCEPTION' && !i['exception_approved_by']) {
            <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'pur.exceptionReason' | translate }}</mat-label>
              <input matInput [(ngModel)]="reason" data-testid="exception-reason" /></mat-form-field>
            <button mat-stroked-button (click)="accept()" data-testid="exception-accept">{{ 'pur.acceptException' | translate }}</button>
          }
          <button mat-flat-button (click)="approve()" data-testid="invoice-approve">{{ 'pur.bap' | translate }}</button>
        </div>
      }
      @if (i['entry_number']) { <p>{{ 'pur.entry' | translate }} <span data-testid="invoice-entry">{{ i['entry_number'] }}</span></p> }
    }
  `,
  styles: `.actions { display: flex; gap: 12px; align-items: center; margin-top: 16px; } .grow { flex: 1; }
    .details { background: rgba(179, 38, 30, 0.08); padding: 8px; white-space: pre-wrap; }`,
})
export class InvoiceDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = PUR_TABS;
  protected readonly fmt = amount;
  protected readonly inv = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected reason = '';
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'line', label: '#', value: (l) => l['line_no'] },
    { key: 'qty', label: 'field.pieces', value: (l) => l['qty_primary'], numeric: true },
    { key: 'qty2', label: 'field.realWeight', value: (l) => l['qty_secondary'], numeric: true },
    { key: 'po', label: 'pur.orderPrice', value: (l) => l['po_price'], numeric: true },
    { key: 'price', label: 'pur.invoicePrice', value: (l) => l['unit_price'], numeric: true },
    { key: 'dev', label: 'pur.deviation', value: (l) => `${l['deviation_pct']} %` },
    { key: 'net', label: 'pur.net', value: (l) => l['net'], numeric: true },
  ];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`purchasing/invoices/${id}`).subscribe({
      next: (i) => { this.inv.set(i); this.lines.set((i['lines'] as Row[]) ?? []); },
      error: (e) => this.notify.error(e),
    });
  }

  accept(): void {
    this.api.post(`purchasing/invoices/${this.id()}/accept-exception`, { reason: this.reason }).subscribe({
      next: () => this.load(this.id()), error: (e) => this.notify.error(e),
    });
  }

  approve(): void {
    this.api.post(`purchasing/invoices/${this.id()}/approve`).subscribe({
      next: () => { this.notify.ok('pur.approved'); this.load(this.id()); }, error: (e) => this.notify.error(e),
    });
  }
}
