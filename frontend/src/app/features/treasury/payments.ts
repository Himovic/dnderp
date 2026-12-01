import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { BankAccount, TRS_TABS } from './treasury.routes';

interface OrderRow {
  id: string;
  number: string;
  execution_date: string;
  status: string;
  total: number;
  signer1: string | null;
  signer2: string | null;
}

/** Payment proposals (supplier items due, verified RIBs only) and the list of payment orders. */
@Component({
  selector: 'erp-payments',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, DataTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="treasury" prefix="trs" [tabs]="tabs" />
    <h1>{{ 'trs.payments' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'trs.bankAccount' | translate }}</mat-label>
        <mat-select [(ngModel)]="bankAccount" data-testid="proposal-bank">
          @for (a of accounts(); track a.id) { <mat-option [value]="a.id">{{ a.code }} — {{ a.bank_name }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'trs.dueUntil' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="dueUntil" data-testid="proposal-due" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'trs.executionDate' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="executionDate" data-testid="proposal-execution" /></mat-form-field>
      <button mat-flat-button (click)="propose()" data-testid="proposal-run">{{ 'trs.propose' | translate }}</button>
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="orders-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }`,
})
export class Payments {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = TRS_TABS;
  protected readonly accounts = signal<BankAccount[]>([]);
  private readonly reload = signal(0);
  protected readonly key = computed(() => `${this.reload()}|${this.company.current()?.id}`);
  protected bankAccount = '';
  protected dueUntil = new Date(Date.now() + 30 * 86400000).toISOString().substring(0, 10);
  protected executionDate = new Date().toISOString().substring(0, 10);
  protected readonly columns: Column<OrderRow>[] = [
    { key: 'number', label: 'fin.number', value: (o) => o.number },
    { key: 'date', label: 'trs.executionDate', value: (o) => o.execution_date },
    { key: 'total', label: 'fin.amount', value: (o) => amount(o.total) },
    { key: 'status', label: 'field.status', value: (o) => this.translate.instant('trs.status.' + o.status),
      status: (o) => String(o.status) },
    { key: 'signers', label: 'trs.signers', value: (o) => [o.signer1, o.signer2].filter((s) => s).join(', ') },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<OrderRow>>(`treasury/companies/${this.company.current()?.id}/payment-orders`,
      { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.init());
      }
    });
  }

  private init(): void {
    const c = this.company.current();
    if (c) {
      this.api.get<BankAccount[]>(`treasury/companies/${c.id}/bank-accounts`).subscribe({
        next: (a) => { this.accounts.set(a); this.bankAccount = a[0]?.id ?? ''; },
        error: () => undefined,
      });
    }
  }

  propose(): void {
    this.api.post<{ id: string }>(`treasury/companies/${this.company.current()?.id}/payment-orders`,
      { bankAccountId: this.bankAccount, dueUntil: this.dueUntil, executionDate: this.executionDate })
      .subscribe({
        next: (o) => this.router.navigate(['/treasury/payments', o.id]),
        error: (e) => this.notify.error(e),
      });
  }

  open(o: OrderRow): void {
    this.router.navigate(['/treasury/payments', o.id]);
  }
}
