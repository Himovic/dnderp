import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

@Component({
  selector: 'erp-orders',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, DataTable, TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    <h1>{{ 'pur.orders' | translate }}</h1>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="orders-table" (rowClick)="open($event)" />
    }
  `,
})
export class Orders {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = PUR_TABS;
  protected readonly key = computed(() => this.company.current()?.id);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (o) => o['number'] as string },
    { key: 'date', label: 'fin.date', value: (o) => o['order_date'] as string },
    { key: 'expected', label: 'pur.expectedDate', value: (o) => (o['expected_date'] as string) ?? '' },
    { key: 'total', label: 'fin.amount', value: (o) => amount(o['total_net']) },
    { key: 'buyer', label: 'pur.buyer', value: (o) => o['buyer'] as string },
    { key: 'status', label: 'field.status', value: (o) => this.translate.instant('pur.status.' + o['status']),
      status: (o) => String(o['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`purchasing/companies/${this.company.current()?.id}/orders`, { page: r.page, size: r.size });

  open(o: Row): void {
    this.router.navigate(['/purchasing/orders', o['id']]);
  }
}
