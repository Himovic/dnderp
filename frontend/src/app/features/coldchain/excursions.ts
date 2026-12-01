import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { COLD_TABS, Row } from './coldchain.routes';

/** Temperature excursions: open, confirmed (lots blocked, NC), short, acknowledged. */
@Component({
  selector: 'erp-excursions',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, TranslatePipe],
  template: `
    <erp-tab-nav base="coldchain" prefix="cold" [tabs]="tabs" />
    <erp-page-header [title]="'cold.excursions' | translate" icon="device_thermostat" [subtitle]="'cold.excursionsHint' | translate" />
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="excursion-table" (rowClick)="open($event)" />
    }
  `,
})
export class Excursions {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = COLD_TABS;
  protected readonly key = computed(() => this.company.current()?.id);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'sensor', label: 'cold.sensor', value: (r) => `${r['sensor_code']} — ${r['sensor_name']}` },
    { key: 'start', label: 'cold.start', value: (r) => String(r['started_at'] ?? '').slice(0, 16).replace('T', ' ') },
    { key: 'end', label: 'cold.end', value: (r) => String(r['ended_at'] ?? '').slice(0, 16).replace('T', ' ') },
    { key: 'peak', label: 'cold.peak', value: (r) => `${r['peak_value']} °C` },
    { key: 'lots', label: 'cold.lotsBlocked', value: (r) => r['lots_blocked'] as number },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('cold.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`coldchain/companies/${this.company.current()?.id}/excursions`, { page: r.page, size: r.size });

  open(r: Row): void {
    this.router.navigate(['/coldchain/excursions', r['id']]);
  }
}
