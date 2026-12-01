import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { Row, SAL_TABS } from './sales.routes';

/** Customer invoice: lines from the delivery notes, credit notes (PCI 6) and receipt with lettering (PCI 7). */
@Component({
  selector: 'erp-sales-invoice-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule,
    MatSelectModule, TranslatePipe],
  template: `
    <erp-tab-nav base="sales" prefix="sal" [tabs]="tabs" />
    @if (invoice(); as inv) {
      <erp-page-header [title]="inv['number'] + ''" icon="receipt_long"
        [subtitle]="inv['customer_name'] + ' · RC ' + inv['customer_rc'] + ' · NIF ' + inv['customer_nif']">
        <erp-status data-testid="si-status" [status]="inv['status']" [label]="'sal.invStatus.' + inv['status'] | translate" />
      </erp-page-header>
      <table class="lines" data-testid="si-lines">
        <tr><th>{{ 'pur.item' | translate }}</th><th>{{ 'field.pieces' | translate }}</th><th>{{ 'field.realWeight' | translate }}</th>
          <th>{{ 'sal.unitPrice' | translate }}</th><th>{{ 'sal.net' | translate }}</th><th>TVA</th><th>{{ 'sal.creditQty' | translate }}</th></tr>
        @for (l of lines(); track l['id']; let i = $index) {
          <tr><td>{{ l['item_code'] }} — {{ l['item_name'] }}</td><td class="num">{{ fmt(l['qty_primary']) }}</td>
            <td class="num">{{ fmt(l['qty_secondary']) }}</td><td class="num">{{ money(l['unit_price']) }}</td>
            <td class="num">{{ money(l['net']) }}</td><td class="num">{{ money(l['vat']) }}</td>
            <td><input type="number" [(ngModel)]="credit[i]" [attr.data-testid]="'cn-qty-' + i" /></td></tr>
        }
      </table>
      <p class="totals" data-testid="si-totals">{{ 'sal.net' | translate }} {{ money(inv['net']) }} · TVA {{ money(inv['vat']) }} ·
        <strong>{{ 'sal.gross' | translate }} {{ money(inv['gross']) }}</strong> · {{ 'sal.dueDate' | translate }} {{ inv['due_date'] }}
        · {{ 'sal.paid' | translate }} {{ money(inv['paid']) }}</p>

      <h2>{{ 'sal.creditNotes' | translate }}</h2>
      <section class="erp-card row">
        <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'sal.creditReason' | translate }}</mat-label>
          <input matInput [(ngModel)]="reason" data-testid="cn-reason" /></mat-form-field>
        <button mat-stroked-button (click)="createCredit()" data-testid="cn-create">{{ 'sal.createCredit' | translate }}</button>
      </section>
      <table class="lines" data-testid="cn-list">
        @for (c of list('creditNotes'); track c['id']) {
          <tr data-testid="cn-row"><td>{{ c['number'] ?? '—' }}</td><td>{{ c['reason'] }}</td><td class="num">{{ money(c['gross']) }}</td>
            <td><erp-status [status]="c['status']" [label]="'sal.cnStatus.' + c['status'] | translate" /></td>
            <td>@if (c['status'] === 'DRAFT') {
              <button mat-button (click)="validateCredit(c)" data-testid="cn-validate">{{ 'sal.validate' | translate }}</button> }</td></tr>
        }
      </table>

      <h2>{{ 'sal.receipt' | translate }}</h2>
      <section class="erp-card row">
        <mat-form-field appearance="outline"><mat-label>{{ 'fin.amount' | translate }}</mat-label>
          <input matInput type="number" [(ngModel)]="rcAmount" data-testid="rc-amount" /></mat-form-field>
        <mat-form-field appearance="outline" class="small"><mat-label>{{ 'sal.method' | translate }}</mat-label>
          <mat-select [(ngModel)]="rcMethod" data-testid="rc-method">
            @for (m of methods; track m) { <mat-option [value]="m">{{ 'sal.methods.' + m | translate }}</mat-option> }
          </mat-select></mat-form-field>
        <mat-form-field appearance="outline" class="small"><mat-label>{{ 'sal.bankAccount' | translate }}</mat-label>
          <input matInput [(ngModel)]="rcAccount" data-testid="rc-account" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'fin.reference' | translate }}</mat-label>
          <input matInput [(ngModel)]="rcReference" data-testid="rc-reference" /></mat-form-field>
        <button mat-flat-button (click)="receive()" data-testid="rc-save"><mat-icon>payments</mat-icon>{{ 'sal.record' | translate }}</button>
      </section>
      @if (lastReceipt(); as r) { <p data-testid="rc-result">{{ r['number'] }} · {{ 'sal.lettering' | translate }} {{ r['lettering'] ?? '—' }}</p> }
    }
  `,
  styles: `.lines { width: 100%; } .lines td, .lines th { padding: 6px 8px; } .lines input { width: 90px; } .num { text-align: end; }
    .row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 8px 0; }
    .grow { flex: 1; min-width: 240px; } .small { width: 150px; } .totals { text-align: end; }`,
})
export class SalesInvoiceDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = SAL_TABS;
  protected readonly fmt = qty;
  protected readonly money = amount;
  protected readonly methods = ['TRANSFER', 'CHEQUE', 'CASH', 'CARD'];
  protected readonly invoice = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected readonly lastReceipt = signal<Row | null>(null);
  protected credit: (number | null)[] = [];
  protected reason = '';
  protected rcAmount: number | null = null;
  protected rcMethod = 'TRANSFER';
  protected rcAccount = '512';
  protected rcReference = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`sales/invoices/${id}`).subscribe({
      next: (i) => {
        const lines = (i['lines'] as Row[]) ?? [];
        this.credit = lines.map(() => null);
        this.invoice.set(i);
        this.lines.set(lines);
        const open = Number(i['gross']) - Number(i['credited']) - Number(i['paid']);
        this.rcAmount = Math.round(open * 100) / 100;
      },
      error: (e) => this.notify.error(e),
    });
  }

  protected list(key: string): Row[] {
    return (this.invoice()?.[key] as Row[]) ?? [];
  }

  createCredit(): void {
    const lines = this.lines().map((l, i) => ({ invoiceLineId: l['id'], qtyPrimary: this.credit[i] }))
      .filter((x) => x.qtyPrimary);
    this.api.post(`sales/invoices/${this.id()}/credit-notes`, { reason: this.reason, lines }).subscribe({
      next: () => this.load(this.id()),
      error: (e) => this.notify.error(e),
    });
  }

  validateCredit(c: Row): void {
    this.api.post(`sales/credit-notes/${c['id']}/validate`).subscribe({
      next: () => this.load(this.id()),
      error: (e) => this.notify.error(e),
    });
  }

  receive(): void {
    this.api.post<Row>(`sales/companies/${this.company.current()?.id}/receipts`, {
      customerId: this.invoice()?.['customer_id'], date: null, amount: this.rcAmount, method: this.rcMethod,
      bankAccount: this.rcAccount, reference: this.rcReference || null, invoiceIds: [this.id()],
    }).subscribe({
      next: (r) => {
        this.lastReceipt.set(r);
        this.load(this.id());
      },
      error: (e) => this.notify.error(e),
    });
  }
}
