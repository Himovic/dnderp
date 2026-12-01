import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { StatusChip } from '../../shared/status-chip';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

interface LineEntry {
  qty: number | null;
  qty2: number | null;
  lot: string;
  price: number | null;
}

/** Purchase order: lines with received / remaining quantities, receipts (PCI 4) and invoices (PCI 5). */
@Component({
  selector: 'erp-order-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusChip, TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, RouterLink, TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    @if (po(); as o) {
      <h1 data-testid="po-number">{{ o['number'] }} — {{ o['supplierName'] }}</h1>
      <p><erp-status data-testid="po-status" [status]="o['status']" [label]="'pur.status.' + o['status'] | translate" /> ·
        {{ 'fin.amount' | translate }} {{ fmt(o['total_net']) }} · {{ 'pur.buyer' | translate }} {{ o['buyer'] }}</p>
      <table class="lines" data-testid="po-lines">
        <tr><th>#</th><th>{{ 'pur.item' | translate }}</th><th>{{ 'pur.ordered' | translate }}</th>
          <th>{{ 'pur.received' | translate }}</th><th>{{ 'pur.remaining' | translate }}</th><th>{{ 'pur.unitPrice' | translate }}</th>
          <th>{{ 'field.pieces' | translate }}</th><th>{{ 'field.realWeight' | translate }}</th><th>{{ 'pur.lot' | translate }}</th>
          <th>{{ 'pur.invoicePrice' | translate }}</th></tr>
        @for (l of lines(); track l['id']; let i = $index) {
          <tr data-testid="po-line">
            <td>{{ l['line_no'] }}</td><td>{{ l['item_code'] ?? l['description'] }}</td>
            <td class="num">{{ l['qty_primary'] }}</td><td class="num" [attr.data-testid]="'received-' + i">{{ l['received_primary'] }}</td>
            <td class="num" [attr.data-testid]="'remaining-' + i">{{ l['remaining_primary'] }}</td><td class="num">{{ l['unit_price'] }}</td>
            <td><input type="number" [(ngModel)]="entries[i].qty" [attr.data-testid]="'entry-qty-' + i" /></td>
            <td><input type="number" [(ngModel)]="entries[i].qty2" [attr.data-testid]="'entry-qty2-' + i" /></td>
            <td><input [(ngModel)]="entries[i].lot" [attr.data-testid]="'entry-lot-' + i" size="8" /></td>
            <td><input type="number" [(ngModel)]="entries[i].price" [attr.data-testid]="'entry-price-' + i" /></td>
          </tr>
        }
      </table>
      <div class="actions">
        @if (o['status'] === 'ISSUED' || o['status'] === 'PARTIALLY_RECEIVED') {
          <mat-form-field appearance="outline"><mat-label>{{ 'pur.deliveryNote' | translate }}</mat-label>
            <input matInput [(ngModel)]="deliveryNote" data-testid="receipt-note" /></mat-form-field>
          <button mat-flat-button (click)="receive()" data-testid="receipt-save">{{ 'pur.receive' | translate }}</button>
        }
        <mat-form-field appearance="outline"><mat-label>{{ 'pur.supplierInvoice' | translate }}</mat-label>
          <input matInput [(ngModel)]="supplierNumber" data-testid="invoice-number" /></mat-form-field>
        <button mat-stroked-button (click)="invoice()" data-testid="invoice-save">{{ 'pur.recordInvoice' | translate }}</button>
      </div>
      <h2>{{ 'pur.receipts' | translate }}</h2>
      <erp-simple-table [columns]="receiptColumns" [rows]="receipts()" testId="po-receipts" />
      <h2>{{ 'pur.invoices' | translate }}</h2>
      <table class="lines" data-testid="po-invoices">
        @for (i of invoices(); track i['id']) {
          <tr><td><a [routerLink]="['/purchasing/invoices', i['id']]" data-testid="invoice-link">{{ i['number'] }}</a></td>
            <td>{{ i['supplier_number'] }}</td><td class="num">{{ fmt(i['gross']) }}</td>
            <td>{{ 'pur.match.' + i['match_status'] | translate }}</td><td>{{ 'pur.status.' + i['status'] | translate }}</td></tr>
        }
      </table>
    }
  `,
  styles: `.lines { width: 100%; } .lines td, .lines th { padding: 4px 6px; } .lines input { width: 90px; }
    .num { text-align: end; } .actions { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; margin: 12px 0; }`,
})
export class OrderDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  protected readonly tabs = PUR_TABS;
  protected readonly fmt = amount;
  protected readonly po = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected readonly receipts = signal<Row[]>([]);
  protected readonly invoices = signal<Row[]>([]);
  protected entries: LineEntry[] = [];
  protected deliveryNote = '';
  protected supplierNumber = '';
  protected readonly receiptColumns: SimpleColumn<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] },
    { key: 'delivered', label: 'pur.deliveredAt', value: (r) => String(r['delivered_at'] ?? '').substring(0, 16) },
    { key: 'receiver', label: 'pur.receiver', value: (r) => r['receiver'] },
    { key: 'late', label: 'pur.lateWarning', value: (r) => r['late_warning'] ?? '' },
  ];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`purchasing/orders/${id}`).subscribe({
      next: (o) => {
        const lines = (o['lines'] as Row[]) ?? [];
        this.entries = lines.map(() => ({ qty: null, qty2: null, lot: '', price: null }));
        this.po.set(o);
        this.lines.set(lines);
        this.receipts.set((o['receipts'] as Row[]) ?? []);
        this.invoices.set((o['invoices'] as Row[]) ?? []);
      },
      error: (e) => this.notify.error(e),
    });
  }

  receive(): void {
    const lines = this.lines().map((l, i) => ({ l, e: this.entries[i] })).filter((x) => x.e.qty)
      .map((x) => ({ poLineId: x.l['id'], qtyPrimary: x.e.qty, qtySecondary: x.e.qty2, lotNumber: x.e.lot || null,
        expiryDate: null, locationId: null }));
    this.api.post(`purchasing/orders/${this.id()}/receipts`, { deliveredAt: null, deliveryNote: this.deliveryNote, lines })
      .subscribe({ next: () => { this.notify.ok('pur.received'); this.load(this.id()); }, error: (e) => this.notify.error(e) });
  }

  invoice(): void {
    const lines = this.lines().map((l, i) => ({ l, e: this.entries[i] })).filter((x) => x.e.qty || x.e.qty2)
      .map((x) => ({ poLineId: x.l['id'], qtyPrimary: x.e.qty, qtySecondary: x.e.qty2,
        unitPrice: x.e.price ?? x.l['unit_price'] }));
    this.api.post<Row>(`purchasing/orders/${this.id()}/invoices`, { supplierNumber: this.supplierNumber, invoiceDate: null,
      dueDate: null, lines, documentId: null })
      .subscribe({ next: (i) => this.router.navigate(['/purchasing/invoices', i['id']]), error: (e) => this.notify.error(e) });
  }
}
