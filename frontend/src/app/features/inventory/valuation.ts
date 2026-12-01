import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { KpiCard } from '../../shared/kpi-card';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { INV_TABS, Row, qty } from './inventory.routes';

/** Valuation at weighted average cost; per stock account, the stock value is compared with the ledger. */
@Component({
  selector: 'erp-valuation',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, KpiCard, TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    <erp-page-header [title]="'inv.valuation' | translate" icon="calculate" [subtitle]="'inv.valuationHint' | translate" />
    <div class="kpis" data-testid="valuation-accounts">
      @for (a of accounts(); track a['stock_account']) {
        <erp-kpi-card icon="account_balance" [label]="('inv.account' | translate) + ' ' + a['stock_account']"
          [value]="fmt(a['value']) + ' DA'" [hint]="('inv.ledger' | translate) + ' ' + fmt(a['ledger']) + ' · Δ ' + fmt(a['difference'])"
          [tone]="isZero(a['difference']) ? 'ok' : 'ko'" [testId]="'valuation-' + a['stock_account']" />
      }
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="valuation-table" />
    }
  `,
  styles: `.kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 12px; margin-bottom: 16px; }`,
})
export class Valuation {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = INV_TABS;
  protected readonly fmt = amount;
  protected readonly accounts = signal<Row[]>([]);
  protected readonly key = computed(() => this.company.current()?.id);
  protected readonly columns: Column<Row>[] = [
    { key: 'item', label: 'pur.item', value: (r) => `${r['item_code'] ?? ''} — ${r['item_name'] ?? ''}` },
    { key: 'account', label: 'inv.account', value: (r) => r['stock_account'] as string },
    { key: 'qty', label: 'field.pieces', value: (r) => qty(r['qty_primary']) },
    { key: 'basis', label: 'inv.basisQty', value: (r) => `${qty(r['quantity'])} (${r['basis'] === 'SECONDARY' ? 'kg' : r['stock_uom'] ?? ''})` },
    { key: 'cost', label: 'inv.unitCost', value: (r) => amount(r['unit_cost']) },
    { key: 'value', label: 'fin.amount', value: (r) => amount(r['value']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`inventory/companies/${this.company.current()?.id}/valuation`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`inventory/companies/${c.id}/valuation/accounts`).subscribe({
          next: (a) => this.accounts.set(a), error: (e) => this.notify.error(e) }));
      }
    });
  }

  isZero(v: unknown): boolean {
    return Math.abs(Number(v ?? 0)) < 1;
  }
}
