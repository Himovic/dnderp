import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { INT_STYLES, INT_TABS, Row, at } from './integration.routes';

/** Interface incidents: failed, dead or stuck messages and silent interfaces; resolved by replay, discard or traffic. */
@Component({
  selector: 'erp-int-incidents',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, TranslatePipe],
  template: `
    <erp-tab-nav base="integration" prefix="int" [tabs]="tabs" />
    <erp-page-header [title]="'int.incidents' | translate" icon="report" [subtitle]="'int.incidentsHint' | translate" />
    <div class="row erp-card">
      <select (change)="status.set($any($event.target).value)" data-testid="int-incident-status">
        <option value="">{{ 'int.allStatuses' | translate }}</option>
        @for (s of ['OPEN', 'RESOLVED']; track s) { <option [value]="s" [selected]="s === status()">{{ 'int.incidentStatus.' + s | translate }}</option> }
      </select>
    </div>
    <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="int-incidents" (rowClick)="open($event)" />
  `,
  styles: INT_STYLES,
})
export class IntegrationIncidents {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly tabs = INT_TABS;
  protected readonly status = signal('OPEN');
  protected readonly key = computed(() => this.status());
  protected readonly columns: Column<Row>[] = [
    { key: 'raised', label: 'int.raisedAt', value: (r) => at(r['raised_at']) },
    { key: 'interface', label: 'int.code', value: (r) => r['interface_code'] as string },
    { key: 'kind', label: 'int.incidentKind', value: (r) => this.translate.instant('int.incidentType.' + r['kind']) },
    { key: 'detail', label: 'int.detail', value: (r) => String(r['detail'] ?? '').substring(0, 120) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('int.incidentStatus.' + r['status']), status: (r) => String(r['status']) },
    { key: 'resolved', label: 'int.resolvedBy', value: (r) => (r['resolved_by'] ? `${r['resolved_by']} ${at(r['resolved_at'])}` : '') },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>('integration/incidents', { status: this.status(), page: r.page, size: r.size });

  open(r: Row): void {
    if (r['message_id']) {
      this.router.navigate(['/integration/messages', r['message_id']]);
    } else {
      this.router.navigate(['/integration/messages'], { queryParams: { interface: r['interface_code'] } });
    }
  }
}
