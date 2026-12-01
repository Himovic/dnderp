import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { Row } from './customerportal.routes';

/** Customer self-service: catalogue at the customer's prices, order, orders, invoices with open amounts. */
@Component({
  selector: 'erp-my-space',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule,
    TranslatePipe],
  template: `
    @if (profile(); as p) {
      <erp-page-header [title]="p['customer'] + ''" icon="storefront" [subtitle]="('cp.balance' | translate) + ' ' + money(p['balance']) + ' DA'" />
    }
    <h2>{{ 'cp.catalogue' | translate }}</h2>
    <table class="lines" data-testid="cp-catalogue">
      <tr><th>{{ 'pur.item' | translate }}</th><th>{{ 'sal.unitPrice' | translate }}</th><th>{{ 'field.pieces' | translate }}</th></tr>
      @for (c of catalogue(); track c['itemId']; let i = $index) {
        <tr data-testid="cp-item"><td>{{ c['code'] }} — {{ c['name'] }}</td>
          <td class="num">{{ money(c['unitPrice']) }} {{ c['priceBasis'] === 'SECONDARY' ? '/ kg' : '/ ' + c['unit'] }}</td>
          <td><input type="number" [(ngModel)]="quantities[i]" [attr.data-testid]="'cp-qty-' + i" /></td></tr>
      }
    </table>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'sal.customerRef' | translate }}</mat-label>
        <input matInput [(ngModel)]="reference" data-testid="cp-reference" /></mat-form-field>
      <button mat-flat-button (click)="order()" data-testid="cp-order"><mat-icon>shopping_cart_checkout</mat-icon>{{ 'cp.order' | translate }}</button>
      @if (placed()) { <span data-testid="cp-result">{{ 'sal.status.' + placed() | translate }}</span> }
    </div>
    <h2>{{ 'cp.orders' | translate }}</h2>
    <erp-simple-table [columns]="orderColumns" [rows]="orders()" testId="cp-orders" />
    <h2>{{ 'cp.invoices' | translate }}</h2>
    <erp-simple-table [columns]="invoiceColumns" [rows]="invoices()" testId="cp-invoices" />
  `,
  styles: `.lines { width: 100%; } .lines td, .lines th { padding: 6px 8px; } .lines input { width: 90px; } .num { text-align: end; }
    .row { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; margin: 12px 0; }`,
})
export class MySpace {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly money = amount;
  protected readonly profile = signal<Row | null>(null);
  protected readonly catalogue = signal<Row[]>([]);
  protected readonly orders = signal<Row[]>([]);
  protected readonly invoices = signal<Row[]>([]);
  protected readonly placed = signal<string>('');
  protected quantities: (number | null)[] = [];
  protected reference = '';
  protected readonly orderColumns: SimpleColumn<Row>[] = [
    { key: 'number', label: 'fin.number', value: (o) => o['number'] },
    { key: 'date', label: 'fin.date', value: (o) => o['orderDate'] },
    { key: 'ref', label: 'sal.customerRef', value: (o) => o['customerReference'] ?? '' },
    { key: 'gross', label: 'sal.gross', value: (o) => o['gross'], numeric: true },
    { key: 'status', label: 'field.status', value: (o) => this.translate.instant('sal.status.' + o['status']) },
  ];
  protected readonly invoiceColumns: SimpleColumn<Row>[] = [
    { key: 'number', label: 'fin.number', value: (i) => i['number'] },
    { key: 'date', label: 'fin.date', value: (i) => i['invoiceDate'] },
    { key: 'due', label: 'sal.dueDate', value: (i) => i['dueDate'] },
    { key: 'gross', label: 'sal.gross', value: (i) => i['gross'], numeric: true },
    { key: 'open', label: 'cp.open', value: (i) => i['open'], numeric: true },
  ];

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.get<Row>('customerportal/me').subscribe({ next: (p) => this.profile.set(p), error: (e) => this.notify.error(e) });
    this.api.get<Row[]>('customerportal/me/catalogue').subscribe((c) => {
      this.catalogue.set(c);
      this.quantities = c.map(() => null);
    });
    this.api.get<Page<Row>>('customerportal/me/orders').subscribe((o) => this.orders.set(o.content));
    this.api.get<Row[]>('customerportal/me/invoices').subscribe((i) => this.invoices.set(i));
  }

  order(): void {
    const lines = this.catalogue().map((c, i) => ({ itemId: c['itemId'], qtyPrimary: this.quantities[i] }))
      .filter((l) => l.qtyPrimary);
    this.api.post<Row>('customerportal/me/orders', { customerReference: this.reference || null, requestedDate: null,
      deliveryAddress: null, lines }).subscribe({
      next: (r) => {
        this.placed.set(r['status'] as string);
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }
}
