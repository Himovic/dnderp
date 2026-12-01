import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Row, SAL_TABS } from './sales.routes';

/** Sales orders with their control status (discount pending, credit blocked, confirmed…). */
@Component({
  selector: 'erp-sales-orders',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, MatButtonModule, MatButtonToggleModule, MatIconModule, RouterLink, TranslatePipe],
  template: `
    <erp-tab-nav base="sales" prefix="sal" [tabs]="tabs" />
    <erp-page-header [title]="'sal.orders' | translate" icon="sell" [subtitle]="'sal.ordersHint' | translate">
      <a mat-flat-button routerLink="/sales/orders/new" data-testid="so-new"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</a>
    </erp-page-header>
    <mat-button-toggle-group [value]="status()" (change)="status.set($event.value)" class="filters">
      @for (s of statuses; track s) {
        <mat-button-toggle [value]="s" [attr.data-testid]="'so-filter-' + (s || 'ALL')">{{ (s ? 'sal.status.' + s : 'inv.all') | translate }}</mat-button-toggle>
      }
    </mat-button-toggle-group>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="so-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.filters { margin-bottom: 12px; flex-wrap: wrap; }`,
})
export class SalesOrdersPage {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = SAL_TABS;
  protected readonly statuses = ['', 'DISCOUNT_PENDING', 'CREDIT_BLOCKED', 'CONFIRMED', 'DELIVERED', 'INVOICED'];
  protected readonly status = signal('');
  protected readonly key = computed(() => `${this.company.current()?.id}/${this.status()}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (o) => o['number'] as string },
    { key: 'date', label: 'fin.date', value: (o) => o['order_date'] as string },
    { key: 'customer', label: 'sal.customer', value: (o) => o['customer_name'] as string },
    { key: 'channel', label: 'sal.channel', value: (o) => o['channel'] as string },
    { key: 'gross', label: 'sal.gross', value: (o) => amount(o['total_gross']) },
    { key: 'status', label: 'field.status', value: (o) => this.translate.instant('sal.status.' + o['status']),
      status: (o) => String(o['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`sales/companies/${this.company.current()?.id}/orders`,
      { page: r.page, size: r.size, status: this.status() || undefined });

  open(o: Row): void {
    this.router.navigate(['/sales/orders', o['id']]);
  }
}
