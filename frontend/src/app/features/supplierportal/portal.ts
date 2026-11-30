import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';

type Row = Record<string, unknown>;

/**
 * A supplier account sees its own orders (confirmation, invoice deposit) and invoices with their payment
 * status; an internal user manages portal accounts and processes deposited invoices.
 */
@Component({
  selector: 'erp-supplier-portal',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    @if (profile(); as p) {
      <h1 data-testid="portal-partner">{{ p['partner'] }}</h1>
      <h2>{{ 'portal.orders' | translate }}</h2>
      <table class="lines" data-testid="portal-orders">
        @for (o of orders(); track o['id']) {
          <tr data-testid="portal-order">
            <td>{{ o['number'] }}</td><td>{{ o['orderDate'] }}</td><td class="num">{{ fmt(o['totalNet']) }}</td>
            <td>{{ o['supplierConfirmed'] ? ('portal.confirmed' | translate) : '' }}</td>
            <td>@if (!o['supplierConfirmed']) {
              <button mat-button (click)="confirm(o)" data-testid="portal-confirm">{{ 'portal.confirm' | translate }}</button>
            }</td>
            <td><button mat-button (click)="selected.set(o)" data-testid="portal-deposit-open">{{ 'portal.deposit' | translate }}</button></td>
          </tr>
        }
      </table>
      @if (selected(); as o) {
        <div class="row">
          <strong>{{ o['number'] }}</strong>
          <mat-form-field appearance="outline"><mat-label>{{ 'pur.supplierInvoice' | translate }}</mat-label>
            <input matInput [(ngModel)]="invoiceNumber" data-testid="portal-invoice-number" /></mat-form-field>
          <mat-form-field appearance="outline"><mat-label>{{ 'fin.amount' | translate }}</mat-label>
            <input matInput type="number" [(ngModel)]="invoiceAmount" data-testid="portal-invoice-amount" /></mat-form-field>
          <input type="file" accept="application/pdf" (change)="pick($event)" data-testid="portal-invoice-file" />
          <button mat-flat-button (click)="deposit(o)" data-testid="portal-deposit">{{ 'portal.deposit' | translate }}</button>
        </div>
      }
      <h2>{{ 'portal.invoices' | translate }}</h2>
      <erp-simple-table [columns]="invoiceColumns" [rows]="invoices()" testId="portal-invoices" />
    } @else if (internal()) {
      <h1>{{ 'domain.supplierportal' | translate }}</h1>
      <h2>{{ 'portal.accounts' | translate }}</h2>
      <erp-simple-table [columns]="accountColumns" [rows]="accounts()" testId="portal-accounts" />
      <div class="row">
        <mat-form-field appearance="outline"><mat-label>{{ 'field.username' | translate }}</mat-label>
          <input matInput [(ngModel)]="grantUser" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'pur.supplierCode' | translate }}</mat-label>
          <input matInput [(ngModel)]="grantSupplier" /></mat-form-field>
        <button mat-stroked-button (click)="grant()">{{ 'portal.grant' | translate }}</button>
      </div>
      <h2>{{ 'portal.submissions' | translate }}</h2>
      <erp-simple-table [columns]="submissionColumns" [rows]="submissions()" testId="portal-submissions" />
    }
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; } .lines td { padding: 4px 8px; }
    .num { text-align: end; }`,
})
export class Portal {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly lookup = inject(Lookup);
  private readonly company = inject(CompanyContext);
  protected readonly fmt = amount;
  protected readonly profile = signal<Row | null>(null);
  protected readonly internal = signal(false);
  protected readonly orders = signal<Row[]>([]);
  protected readonly invoices = signal<Row[]>([]);
  protected readonly accounts = signal<Row[]>([]);
  protected readonly submissions = signal<Row[]>([]);
  protected readonly selected = signal<Row | null>(null);
  protected invoiceNumber = '';
  protected invoiceAmount: number | null = null;
  protected grantUser = '';
  protected grantSupplier = '';
  private file: File | null = null;
  protected readonly invoiceColumns: SimpleColumn<Row>[] = [
    { key: 'number', label: 'pur.supplierInvoice', value: (i) => i['number'] },
    { key: 'date', label: 'fin.date', value: (i) => i['invoiceDate'] },
    { key: 'due', label: 'pur.dueDate', value: (i) => i['dueDate'] },
    { key: 'gross', label: 'fin.amount', value: (i) => i['gross'], numeric: true },
    { key: 'status', label: 'field.status', value: (i) => i['status'] },
  ];
  protected readonly accountColumns: SimpleColumn<Row>[] = [
    { key: 'user', label: 'field.username', value: (a) => a['username'] },
    { key: 'partner', label: 'fin.partner', value: (a) => a['partner_id'] },
    { key: 'active', label: 'field.active', value: (a) => (a['active'] ? '✓' : '—') },
  ];
  protected readonly submissionColumns: SimpleColumn<Row>[] = [
    { key: 'number', label: 'pur.supplierInvoice', value: (s) => s['supplier_number'] },
    { key: 'amount', label: 'fin.amount', value: (s) => s['amount'], numeric: true },
    { key: 'by', label: 'pur.requester', value: (s) => s['submitted_by'] },
    { key: 'status', label: 'field.status', value: (s) => s['status'] },
  ];

  constructor() {
    this.api.get<Row>('supplierportal/me').subscribe({
      next: (p) => { this.profile.set(p); this.loadSupplier(); },
      error: () => { this.internal.set(true); this.loadInternal(); },
    });
  }

  private loadSupplier(): void {
    this.api.get<Page<Row>>('supplierportal/me/orders').subscribe({ next: (p) => this.orders.set(p.content), error: () => undefined });
    this.api.get<Row[]>('supplierportal/me/invoices').subscribe({ next: (i) => this.invoices.set(i), error: () => undefined });
  }

  private loadInternal(): void {
    const id = this.company.current()?.id;
    if (!id) {
      return;
    }
    this.api.get<Row[]>(`supplierportal/companies/${id}/accounts`).subscribe({ next: (a) => this.accounts.set(a), error: () => undefined });
    this.api.get<Page<Row>>(`supplierportal/companies/${id}/submissions`)
      .subscribe({ next: (s) => this.submissions.set(s.content), error: () => undefined });
  }

  confirm(o: Row): void {
    this.api.post(`supplierportal/me/orders/${o['id']}/confirm`).subscribe({
      next: () => this.loadSupplier(), error: (e) => this.notify.error(e),
    });
  }

  pick(event: Event): void {
    this.file = (event.target as HTMLInputElement).files?.[0] ?? null;
  }

  deposit(o: Row): void {
    const form = new FormData();
    if (this.file) {
      form.append('file', this.file);
    }
    const params = `supplierNumber=${encodeURIComponent(this.invoiceNumber)}&invoiceDate=${new Date().toISOString().substring(0, 10)}`
      + `&amount=${this.invoiceAmount ?? ''}`;
    this.api.postForm(`supplierportal/me/orders/${o['id']}/invoices?${params}`, form).subscribe({
      next: () => { this.notify.ok('portal.deposited'); this.selected.set(null); },
      error: (e) => this.notify.error(e),
    });
  }

  async grant(): Promise<void> {
    try {
      const partnerId = await this.lookup.partner(this.grantSupplier);
      await firstValueFrom(this.api.put(`supplierportal/companies/${this.company.current()?.id}/accounts/${this.grantUser}`,
        { partnerId }));
      this.loadInternal();
    } catch (e) {
      this.notify.error(e);
    }
  }
}
