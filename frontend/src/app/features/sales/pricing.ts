import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Row, SAL_TABS } from './sales.routes';

/** Price lists (activated by another user than their author), discount grid and promotions (PCI 0). */
@Component({
  selector: 'erp-pricing',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, SimpleTable, MatButtonModule, TranslatePipe],
  template: `
    <erp-tab-nav base="sales" prefix="sal" [tabs]="tabs" />
    <erp-page-header [title]="'sal.pricing' | translate" icon="price_change" [subtitle]="'sal.pricingHint' | translate" />
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="price-lists" (rowClick)="show($event)" />
    }
    @if (selected(); as pl) {
      <h2>{{ pl['code'] }} — {{ pl['name'] }}</h2>
      @if (pl['status'] === 'DRAFT') {
        <button mat-flat-button (click)="activate(pl)" data-testid="pl-activate">{{ 'sal.activate' | translate }}</button>
      }
      <erp-simple-table [columns]="priceColumns" [rows]="prices()" testId="prices" />
    }
    <h2>{{ 'sal.grid' | translate }}</h2>
    <erp-simple-table [columns]="gridColumns" [rows]="discounts()" testId="discount-grid" />
    <h2>{{ 'sal.promotions' | translate }}</h2>
    <erp-simple-table [columns]="promoColumns" [rows]="promotions()" testId="promotions" />
  `,
})
export class Pricing {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = SAL_TABS;
  private readonly version = signal(0);
  protected readonly key = computed(() => `${this.company.current()?.id}/${this.version()}`);
  protected readonly selected = signal<Row | null>(null);
  protected readonly discounts = signal<Row[]>([]);
  protected readonly promotions = signal<Row[]>([]);
  protected readonly columns: Column<Row>[] = [
    { key: 'code', label: 'sal.code', value: (r) => r['code'] as string },
    { key: 'name', label: 'sal.name', value: (r) => r['name'] as string },
    { key: 'group', label: 'sal.priceGroup', value: (r) => (r['price_group'] as string) ?? '' },
    { key: 'from', label: 'sal.validFrom', value: (r) => r['valid_from'] as string },
    { key: 'prices', label: 'sal.prices', value: (r) => r['prices'] as number },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('sal.plStatus.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly priceColumns: SimpleColumn<Row>[] = [
    { key: 'item', label: 'pur.item', value: (r) => `${r['item_code']} — ${r['item_name']}` },
    { key: 'price', label: 'sal.unitPrice', value: (r) => amount(r['unit_price']) },
    { key: 'basis', label: 'sal.basis', value: (r) => (r['price_basis'] === 'SECONDARY' ? 'kg' : 'u') },
  ];
  protected readonly gridColumns: SimpleColumn<Row>[] = [
    { key: 'group', label: 'sal.priceGroup', value: (r) => r['price_group'] ?? '*' },
    { key: 'max', label: 'sal.maxDiscount', value: (r) => `${r['max_pct']} %` },
    { key: 'from', label: 'sal.validFrom', value: (r) => r['valid_from'] },
  ];
  protected readonly promoColumns: SimpleColumn<Row>[] = [
    { key: 'code', label: 'sal.code', value: (r) => r['code'] },
    { key: 'label', label: 'fin.label', value: (r) => r['label'] },
    { key: 'pct', label: 'sal.discountPct', value: (r) => `${r['pct']} %` },
    { key: 'to', label: 'sal.validTo', value: (r) => r['valid_to'] },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`sales/companies/${this.company.current()?.id}/price-lists`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row>(`sales/companies/${c.id}/grid`).subscribe({
          next: (g) => {
            this.discounts.set((g['discounts'] as Row[]) ?? []);
            this.promotions.set((g['promotions'] as Row[]) ?? []);
          },
          error: (e) => this.notify.error(e),
        }));
      }
    });
  }

  protected prices(): Row[] {
    return (this.selected()?.['prices'] as Row[]) ?? [];
  }

  show(r: Row): void {
    this.api.get<Row>(`sales/price-lists/${r['id']}`).subscribe({ next: (p) => this.selected.set(p),
      error: (e) => this.notify.error(e) });
  }

  activate(pl: Row): void {
    this.api.post<Row>(`sales/price-lists/${pl['id']}/activate`).subscribe({
      next: (p) => {
        this.selected.set(p);
        this.version.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }
}
