import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Row, SAL_TABS } from './sales.routes';

/** Aged balance (PCI 6), dunning run and customer receipts (PCI 7). */
@Component({
  selector: 'erp-collections',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, SimpleTable, DataTable, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="sales" prefix="sal" [tabs]="tabs" />
    <erp-page-header [title]="'sal.collections' | translate" icon="account_balance_wallet" [subtitle]="'sal.collectionsHint' | translate">
      <button mat-stroked-button (click)="dunning()" data-testid="dunning-run"><mat-icon>notifications_active</mat-icon>{{ 'sal.runDunning' | translate }}</button>
    </erp-page-header>
    <h2>{{ 'sal.aging' | translate }}</h2>
    <erp-simple-table [columns]="agingColumns" [rows]="aging()" testId="aging" />
    <h2>{{ 'sal.receipts' | translate }}</h2>
    @if (company.current()) {
      <erp-data-table [columns]="receiptColumns" [fetch]="fetch" [reloadKey]="key()" testId="receipts" />
    }
  `,
})
export class Collections {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = SAL_TABS;
  protected readonly aging = signal<Row[]>([]);
  protected readonly key = computed(() => this.company.current()?.id);
  protected readonly agingColumns: SimpleColumn<Row>[] = [
    { key: 'customer', label: 'sal.customer', value: (r) => `${r['customer_code']} — ${r['customer_name']}` },
    { key: 'notDue', label: 'sal.notDue', value: (r) => r['not_due'], numeric: true },
    { key: 'd30', label: 'sal.d30', value: (r) => r['d30'], numeric: true },
    { key: 'd60', label: 'sal.d60', value: (r) => r['d60'], numeric: true },
    { key: 'd90', label: 'sal.d90', value: (r) => r['d90'], numeric: true },
    { key: 'over90', label: 'sal.over90', value: (r) => r['over90'], numeric: true },
    { key: 'total', label: 'sal.total', value: (r) => r['total'], numeric: true },
  ];
  protected readonly receiptColumns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'date', label: 'fin.date', value: (r) => r['receipt_date'] as string },
    { key: 'customer', label: 'sal.customer', value: (r) => r['customer_name'] as string },
    { key: 'method', label: 'sal.method', value: (r) => r['method'] as string },
    { key: 'amount', label: 'fin.amount', value: (r) => amount(r['amount']) },
    { key: 'lettering', label: 'sal.lettering', value: (r) => (r['lettering'] as string) ?? '' },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`sales/companies/${this.company.current()?.id}/receipts`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`sales/companies/${c.id}/aging`).subscribe({
          next: (a) => this.aging.set(a), error: (e) => this.notify.error(e) }));
      }
    });
  }

  dunning(): void {
    this.api.post<Row>(`sales/companies/${this.company.current()?.id}/dunning`).subscribe({
      next: () => this.notify.ok('sal.dunningDone'), error: (e) => this.notify.error(e) });
  }
}
