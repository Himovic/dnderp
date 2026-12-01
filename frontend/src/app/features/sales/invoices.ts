import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Row, SAL_TABS } from './sales.routes';

@Component({
  selector: 'erp-sales-invoices',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, TranslatePipe],
  template: `
    <erp-tab-nav base="sales" prefix="sal" [tabs]="tabs" />
    <erp-page-header [title]="'sal.invoices' | translate" icon="receipt_long" [subtitle]="'sal.invoicesHint' | translate" />
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="si-table" (rowClick)="open($event)" />
    }
  `,
})
export class SalesInvoices {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = SAL_TABS;
  protected readonly key = computed(() => this.company.current()?.id);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (i) => i['number'] as string },
    { key: 'date', label: 'fin.date', value: (i) => i['invoice_date'] as string },
    { key: 'due', label: 'sal.dueDate', value: (i) => i['due_date'] as string },
    { key: 'customer', label: 'sal.customer', value: (i) => i['customer_name'] as string },
    { key: 'gross', label: 'sal.gross', value: (i) => amount(i['gross']) },
    { key: 'paid', label: 'sal.paid', value: (i) => amount(i['paid']) },
    { key: 'status', label: 'field.status', value: (i) => this.translate.instant('sal.invStatus.' + i['status']),
      status: (i) => String(i['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`sales/companies/${this.company.current()?.id}/invoices`, { page: r.page, size: r.size });

  open(i: Row): void {
    this.router.navigate(['/sales/invoices', i['id']]);
  }
}
