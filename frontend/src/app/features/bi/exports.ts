import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { BI_TABS, Row } from './bi.routes';

/** Log of the controlled exports: who, when, what, filters, purpose, fingerprint. */
@Component({
  selector: 'erp-bi-exports',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, TranslatePipe],
  template: `
    <erp-tab-nav base="bi" prefix="bi" [tabs]="tabs" />
    <erp-page-header [title]="'bi.exports' | translate" icon="download" [subtitle]="'bi.exportsHint' | translate" />
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="bi-exports" />
    }
  `,
})
export class BiExports {
  private readonly api = inject(ApiClient);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = BI_TABS;
  protected readonly key = computed(() => `${this.company.current()?.id}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'at', label: 'bi.exportedAt', value: (r) => String(r['exported_at'] ?? '').substring(0, 19).replace('T', ' ') },
    { key: 'by', label: 'bi.exportedBy', value: (r) => r['exported_by'] as string },
    { key: 'kpi', label: 'bi.kpi', value: (r) => r['kpi_code'] as string },
    { key: 'content', label: 'bi.contentLabel', value: (r) => this.translate.instant('bi.content.' + r['content']) },
    { key: 'filters', label: 'bi.filters', value: (r) => r['filters'] as string },
    { key: 'rows', label: 'bi.rowCount', value: (r) => String(r['row_count']) },
    { key: 'conf', label: 'bi.confidential', value: (r) => (r['confidential'] ? '✔' : '') },
    { key: 'purpose', label: 'bi.purpose', value: (r) => (r['purpose'] as string) ?? '' },
    { key: 'hash', label: 'bi.fingerprint', value: (r) => String(r['sha256'] ?? '').substring(0, 16) + '…' },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`bi/companies/${this.company.current()?.id}/exports`, { page: r.page, size: r.size });
}
