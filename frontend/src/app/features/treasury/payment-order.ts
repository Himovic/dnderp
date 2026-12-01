import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { StatusChip } from '../../shared/status-chip';
import { TranslatePipe } from '@ngx-translate/core';
import { HttpClient } from '@angular/common/http';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { TRS_TABS } from './treasury.routes';

interface OrderLine {
  partner_name: string;
  rib: string;
  amount: number;
  reference: string | null;
  rib_warning: string | null;
}

interface Order {
  id: string;
  number: string;
  status: string;
  total: number;
  execution_date: string;
  signer1: string | null;
  signer2: string | null;
  executed_by: string | null;
  lines: OrderLine[];
}

/** Payment order: two signatures by distinct mandated signatories, then execution (transfer file). */
@Component({
  selector: 'erp-payment-order',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusChip, TabNav, SimpleTable, MatButtonModule, TranslatePipe],
  template: `
    <erp-tab-nav base="treasury" prefix="trs" [tabs]="tabs" />
    @if (order(); as o) {
      <h1 data-testid="order-number">{{ o.number }}</h1>
      <p><erp-status data-testid="order-status" [status]="o.status" [label]="'trs.status.' + o.status | translate" /> ·
        {{ 'fin.amount' | translate }} <span data-testid="order-total">{{ fmt(o.total) }}</span> ·
        {{ o.execution_date }}
        @if (o.signer1) { · {{ 'trs.signedBy' | translate }} {{ o.signer1 }} }
        @if (o.signer2) { · {{ o.signer2 }} }</p>
      <erp-simple-table [columns]="columns" [rows]="o.lines" testId="order-lines" />
      <div class="actions">
        @if (o.status === 'DRAFT' || o.status === 'SIGNED_1') {
          <button mat-flat-button (click)="sign()" data-testid="order-sign">{{ 'trs.sign' | translate }}</button>
        }
        @if (o.status === 'APPROVED') {
          <button mat-flat-button (click)="execute()" data-testid="order-execute">{{ 'trs.execute' | translate }}</button>
        }
      </div>
    }
  `,
  styles: `.actions { display: flex; gap: 12px; margin-top: 16px; }`,
})
export class PaymentOrder {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly http = inject(HttpClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = TRS_TABS;
  protected readonly fmt = amount;
  protected readonly order = signal<Order | null>(null);
  protected readonly columns: SimpleColumn<OrderLine>[] = [
    { key: 'partner', label: 'fin.partner', value: (l) => l.partner_name },
    { key: 'rib', label: 'RIB', value: (l) => l.rib },
    { key: 'reference', label: 'fin.reference', value: (l) => l.reference ?? '' },
    { key: 'amount', label: 'fin.amount', value: (l) => l.amount, numeric: true },
    { key: 'warning', label: 'trs.ribControl', value: (l) => l.rib_warning ?? '✓' },
  ];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Order>(`treasury/payment-orders/${id}`).subscribe({
      next: (o) => this.order.set(o), error: (e) => this.notify.error(e),
    });
  }

  sign(): void {
    this.api.post<Order>(`treasury/payment-orders/${this.id()}/sign`).subscribe({
      next: () => { this.notify.ok('trs.signed'); this.load(this.id()); },
      error: (e) => this.notify.error(e),
    });
  }

  execute(): void {
    this.http.post(this.api.url(`treasury/payment-orders/${this.id()}/execute`), {}, { responseType: 'blob' }).subscribe({
      next: (blob) => {
        const a = document.createElement('a');
        a.href = URL.createObjectURL(blob);
        a.download = `virements-${this.order()?.number}.csv`;
        a.click();
        URL.revokeObjectURL(a.href);
        this.notify.ok('trs.executed');
        this.load(this.id());
      },
      error: (e) => this.notify.error(e),
    });
  }
}
