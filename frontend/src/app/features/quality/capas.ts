import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { QUA_TABS, Row } from './quality.routes';

/** Corrective and preventive actions, with their effectiveness due date. */
@Component({
  selector: 'erp-capas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    <erp-page-header [title]="'qua.capas' | translate" icon="build_circle" [subtitle]="'qua.capasHint' | translate" />
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="capa-table" (rowClick)="open($event)" />
    }
  `,
})
export class Capas {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly key = computed(() => this.company.current()?.id);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'title', label: 'qua.title', value: (r) => r['title'] as string },
    { key: 'owner', label: 'qua.owner', value: (r) => r['owner'] as string },
    { key: 'due', label: 'qua.effectivenessDue', value: (r) => (r['effectiveness_due'] as string) ?? '' },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('qua.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`quality/companies/${this.company.current()?.id}/capas`, { page: r.page, size: r.size });

  open(r: Row): void {
    this.router.navigate(['/quality/capas', r['id']]);
  }
}
