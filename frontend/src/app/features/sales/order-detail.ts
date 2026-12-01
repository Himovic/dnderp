import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { Row, SAL_TABS } from './sales.routes';

/**
 * Sales order: submission to the controls (discount grid, credit), approvals by the right people, back-order
 * allocation, delivery notes with proof of delivery (scan of the signed BL) and invoicing.
 */
@Component({
  selector: 'erp-sales-order-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule,
    RouterLink, TranslatePipe],
  template: `
    <erp-tab-nav base="sales" prefix="sal" [tabs]="tabs" />
    @if (order(); as o) {
      <erp-page-header [title]="o['number'] + ''" icon="sell" [subtitle]="o['customer_name'] + ' · ' + (o['customer_reference'] ?? '')">
        <erp-status data-testid="so-status" [status]="o['status']" [label]="'sal.status.' + o['status'] | translate" />
      </erp-page-header>
      @if (o['block_reason']) { <p class="erp-card warn" data-testid="so-block">{{ o['block_reason'] }}</p> }
      <table class="lines" data-testid="so-lines">
        <tr><th>#</th><th>{{ 'pur.item' | translate }}</th><th>{{ 'field.pieces' | translate }}</th><th>{{ 'sal.unitPrice' | translate }}</th>
          <th>{{ 'sal.discountPct' | translate }}</th><th>{{ 'sal.net' | translate }}</th><th>{{ 'sal.allocated' | translate }}</th>
          <th>{{ 'sal.backorder' | translate }}</th><th>{{ 'sal.delivered' | translate }}</th><th>{{ 'sal.invoiced' | translate }}</th></tr>
        @for (l of lines(); track l['id']; let i = $index) {
          <tr data-testid="so-line"><td>{{ l['line_no'] }}</td><td>{{ l['item_code'] }} — {{ l['item_name'] }}</td>
            <td class="num">{{ fmt(l['qty_primary']) }}</td>
            <td class="num">{{ money(l['unit_price']) }}{{ l['price_basis'] === 'SECONDARY' ? ' /kg' : '' }}</td>
            <td class="num">{{ fmt(l['discount_pct']) }}{{ l['promotion_code'] ? ' + ' + l['promotion_code'] : '' }}</td>
            <td class="num">{{ money(l['net']) }}</td><td class="num">{{ fmt(l['allocated_primary']) }}</td>
            <td class="num" [attr.data-testid]="'so-backorder-' + i">{{ fmt(l['backorder_primary']) }}</td>
            <td class="num" [attr.data-testid]="'so-delivered-' + i">{{ fmt(l['delivered_primary']) }}</td>
            <td class="num">{{ fmt(l['invoiced_primary']) }}</td></tr>
        }
      </table>
      <p class="totals" data-testid="so-totals">{{ 'sal.net' | translate }} {{ money(o['total_net']) }} · TVA {{ money(o['total_vat']) }} ·
        <strong>{{ 'sal.gross' | translate }} {{ money(o['total_gross']) }}</strong></p>
      <section class="erp-card actions">
        @if (o['status'] === 'DRAFT') {
          <button mat-flat-button (click)="act('submit')" data-testid="so-submit"><mat-icon>send</mat-icon>{{ 'sal.submit' | translate }}</button>
        }
        @if (o['status'] === 'DISCOUNT_PENDING') {
          <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'inv.reason' | translate }}</mat-label>
            <input matInput [(ngModel)]="reason" data-testid="so-reason" /></mat-form-field>
          <button mat-flat-button (click)="act('approve-discount', { comment: reason })" data-testid="so-approve-discount">{{ 'sal.approveDiscount' | translate }}</button>
        }
        @if (o['status'] === 'CREDIT_BLOCKED') {
          <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'inv.reason' | translate }}</mat-label>
            <input matInput [(ngModel)]="reason" data-testid="so-reason" /></mat-form-field>
          <button mat-flat-button (click)="act('release-credit', { reason })" data-testid="so-release">{{ 'sal.releaseCredit' | translate }}</button>
        }
        @if (o['status'] === 'CONFIRMED' || o['status'] === 'PARTIALLY_DELIVERED') {
          <button mat-stroked-button (click)="act('allocate')" data-testid="so-allocate"><mat-icon>inventory</mat-icon>{{ 'sal.allocate' | translate }}</button>
        }
        @if (o['status'] === 'DELIVERED' || o['status'] === 'PARTIALLY_DELIVERED') {
          <button mat-flat-button (click)="act('invoice')" data-testid="so-invoice"><mat-icon>receipt_long</mat-icon>{{ 'sal.invoice' | translate }}</button>
        }
      </section>
      <h2>{{ 'sal.deliveries' | translate }}</h2>
      <table class="lines" data-testid="so-deliveries">
        @for (d of list('deliveries'); track d['id']) {
          <tr data-testid="so-delivery"><td>{{ d['number'] }}</td>
            <td><erp-status [status]="d['status']" [label]="'sal.deliveryStatus.' + d['status'] | translate" /></td>
            <td>{{ d['pod_signed_by'] ?? '' }}</td>
            <td>@if (d['status'] === 'SHIPPED') {
              <input [(ngModel)]="signer" [placeholder]="'sal.signedBy' | translate" data-testid="pod-signer" />
              <input type="file" accept=".pdf,image/*" (change)="pod(d, $event)" data-testid="pod-file" />
            }</td></tr>
        } @empty { <tr><td class="muted">{{ 'common.noData' | translate }}</td></tr> }
      </table>
      <h2>{{ 'sal.invoices' | translate }}</h2>
      <table class="lines" data-testid="so-invoices">
        @for (i of list('invoices'); track i['id']) {
          <tr><td><a [routerLink]="['/sales/invoices', i['id']]" data-testid="so-invoice-link">{{ i['number'] }}</a></td>
            <td>{{ i['invoice_date'] }}</td><td class="num">{{ money(i['gross']) }}</td><td>{{ 'sal.invStatus.' + i['status'] | translate }}</td></tr>
        }
      </table>
    }
  `,
  styles: `.lines { width: 100%; } .lines td, .lines th { padding: 6px 8px; } .num { text-align: end; }
    .warn { border-inline-start: 4px solid var(--erp-warning); padding: 10px 14px; }
    .actions { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; padding: 12px 16px; margin: 12px 0; }
    .grow { flex: 1; min-width: 240px; } .totals { text-align: end; } .muted { color: var(--mat-sys-on-surface-variant); }`,
})
export class SalesOrderDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  protected readonly tabs = SAL_TABS;
  protected readonly fmt = qty;
  protected readonly money = amount;
  protected readonly order = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected reason = '';
  protected signer = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`sales/orders/${id}`).subscribe({
      next: (o) => {
        this.order.set(o);
        this.lines.set((o['lines'] as Row[]) ?? []);
      },
      error: (e) => this.notify.error(e),
    });
  }

  protected list(key: string): Row[] {
    return (this.order()?.[key] as Row[]) ?? [];
  }

  act(action: string, body: unknown = {}): void {
    this.api.post<Row>(`sales/orders/${this.id()}/${action}`, body).subscribe({
      next: (r) => {
        if (action === 'invoice') {
          this.router.navigate(['/sales/invoices', r['id']]);
        } else {
          this.order.set(r);
          this.lines.set((r['lines'] as Row[]) ?? []);
        }
      },
      error: (e) => this.notify.error(e),
    });
  }

  pod(d: Row, event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    const form = new FormData();
    form.append('signedBy', this.signer);
    if (file) {
      form.append('file', file);
    }
    this.api.postForm(`sales/deliveries/${d['id']}/pod`, form).subscribe({
      next: () => this.load(this.id()),
      error: (e) => this.notify.error(e),
    });
  }
}
