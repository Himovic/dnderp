import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { MNT_TABS, Row } from './maintenance.routes';

/** Work orders (preventive and corrective), by priority; generation of the due preventive orders. */
@Component({
  selector: 'erp-workorders',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="maintenance" prefix="mnt" [tabs]="tabs" />
    <erp-page-header [title]="'mnt.workorders' | translate" icon="engineering" [subtitle]="'mnt.workordersHint' | translate">
      <button mat-stroked-button (click)="generate()" data-testid="wo-generate"><mat-icon>event_repeat</mat-icon>{{ 'mnt.generate' | translate }}</button>
    </erp-page-header>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="wo-table" (rowClick)="open($event)" />
    }
  `,
})
export class WorkOrders {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = MNT_TABS;
  protected readonly reload = signal(0);
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.reload()}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'kind', label: 'mnt.kind', value: (r) => this.translate.instant('mnt.kindOf.' + r['kind']) },
    { key: 'priority', label: 'mnt.priority', value: (r) => `P${r['priority']}` },
    { key: 'equipment', label: 'mnt.equipment', value: (r) => `${r['equipment_code']} — ${r['equipment_name']}` },
    { key: 'title', label: 'mnt.title', value: (r) => r['title'] as string },
    { key: 'date', label: 'mnt.plannedDate', value: (r) => r['planned_date'] as string },
    { key: 'total', label: 'fin.amount', value: (r) => amount(r['total_cost']) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('mnt.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`maintenance/companies/${this.company.current()?.id}/workorders`, { page: r.page, size: r.size });

  generate(): void {
    this.api.post<Row>(`maintenance/companies/${this.company.current()?.id}/plans/generate`).subscribe({
      next: (r) => {
        this.notify.ok((r['created'] as unknown[]).length ? 'mnt.generated' : 'mnt.nothingDue');
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }

  open(r: Row): void {
    this.router.navigate(['/maintenance/workorders', r['id']]);
  }
}
