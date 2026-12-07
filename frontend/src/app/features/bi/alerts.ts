import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { LanguageService } from '../../core/i18n/language.service';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { BI_STYLES, BI_TABS, Row, formatValue, label } from './bi.routes';

/** Threshold alerts: raised by the monthly computation, acknowledged with an analysis, closed back to normal. */
@Component({
  selector: 'erp-bi-alerts',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="bi" prefix="bi" [tabs]="tabs" />
    <erp-page-header [title]="'bi.alerts' | translate" icon="notifications_active" [subtitle]="'bi.alertsHint' | translate" />
    <div class="row erp-card">
      <select (change)="status.set($any($event.target).value)" data-testid="bi-alert-status">
        <option value="" [selected]="!status()">{{ 'bi.all' | translate }}</option>
        @for (s of statuses; track s) { <option [value]="s" [selected]="s === status()">{{ 'bi.alertStatus.' + s | translate }}</option> }
      </select>
    </div>
    @if (selected(); as a) {
      <div class="row erp-card" data-testid="bi-ack-panel">
        <strong>{{ name(a) }} — {{ a['period'] }} — {{ format(a['value'], a['unit']) }}</strong>
        <textarea class="grow" [placeholder]="'bi.analysis' | translate" [value]="comment()" (input)="comment.set($any($event.target).value)" data-testid="bi-ack-comment"></textarea>
        <button mat-flat-button (click)="acknowledge(a)" data-testid="bi-ack"><mat-icon>task_alt</mat-icon>{{ 'bi.acknowledge' | translate }}</button>
        <button mat-stroked-button (click)="drill(a)"><mat-icon>query_stats</mat-icon>{{ 'bi.analyse' | translate }}</button>
      </div>
    }
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="bi-alerts" (rowClick)="select($event)" />
    }
  `,
  styles: BI_STYLES,
})
export class BiAlerts {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly lang = inject(LanguageService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = BI_TABS;
  protected readonly statuses = ['OPEN', 'ACKNOWLEDGED', 'CLOSED'];
  protected readonly status = signal('OPEN');
  protected readonly reload = signal(0);
  protected readonly selected = signal<Row | null>(null);
  protected readonly comment = signal('');
  protected readonly format = formatValue;
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.status()}-${this.reload()}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'kpi', label: 'bi.kpi', value: (r) => this.name(r) },
    { key: 'period', label: 'bi.period', value: (r) => r['period'] as string },
    { key: 'level', label: 'bi.levelLabel', value: (r) => this.translate.instant('bi.level.' + r['level']), status: (r) => String(r['level']) },
    { key: 'value', label: 'bi.value', value: (r) => formatValue(r['value'], r['unit']) },
    { key: 'threshold', label: 'bi.threshold', value: (r) => formatValue(r['threshold'], r['unit']) },
    { key: 'raised', label: 'bi.raisedAt', value: (r) => String(r['raised_at'] ?? '').substring(0, 16).replace('T', ' ') },
    { key: 'ack', label: 'bi.acknowledgedBy', value: (r) => (r['acknowledged_by'] as string) ?? '' },
    { key: 'comment', label: 'bi.analysis', value: (r) => (r['comment'] as string) ?? '' },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('bi.alertStatus.' + r['status']), status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`bi/companies/${this.company.current()?.id}/alerts`, { status: this.status(), page: r.page, size: r.size });

  name(r: Row): string {
    return label(r, this.lang.current()) || String(r['kpi_code']);
  }

  select(r: Row): void {
    this.selected.set(r['status'] === 'OPEN' ? r : null);
    this.comment.set('');
    if (r['status'] !== 'OPEN') {
      this.drill(r);
    }
  }

  drill(r: Row): void {
    this.router.navigate(['/bi/kpi', r['kpi_code']], { queryParams: { month: r['period'] } });
  }

  acknowledge(a: Row): void {
    this.api.post<Row>(`bi/alerts/${a['id']}/acknowledgement`, { comment: this.comment() }).subscribe({
      next: () => {
        this.notify.ok('bi.acknowledged');
        this.selected.set(null);
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }
}
