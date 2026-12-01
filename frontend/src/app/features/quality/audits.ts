import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row } from './quality.routes';

/** Audits (internal, supplier, HACCP, certification): planning and list. */
@Component({
  selector: 'erp-audits',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    <erp-page-header [title]="'qua.audits' | translate" icon="policy" [subtitle]="'qua.auditsHint' | translate" />
    <section class="erp-card row">
      <select [(ngModel)]="kind" data-testid="audit-kind">
        @for (k of kinds; track k) { <option [value]="k">{{ 'qua.auditKind.' + k | translate }}</option> }
      </select>
      <input class="grow" [(ngModel)]="scope" [placeholder]="'qua.scope' | translate" data-testid="audit-scope" />
      <input type="date" [(ngModel)]="date" data-testid="audit-date" />
      <button mat-flat-button (click)="plan()" data-testid="audit-plan"><mat-icon>event</mat-icon>{{ 'qua.planAudit' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="audit-table" (rowClick)="open($event)" />
    }
  `,
  styles: QUA_STYLES,
})
export class Audits {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly kinds = ['INTERNAL', 'SUPPLIER', 'HACCP', 'CUSTOMER', 'CERTIFICATION'];
  protected readonly key = computed(() => this.company.current()?.id);
  protected kind = 'INTERNAL';
  protected scope = '';
  protected date = new Date().toISOString().slice(0, 10);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'kind', label: 'qua.kind', value: (r) => this.translate.instant('qua.auditKind.' + r['kind']) },
    { key: 'scope', label: 'qua.scope', value: (r) => r['scope'] as string },
    { key: 'date', label: 'field.date', value: (r) => r['planned_date'] as string },
    { key: 'lead', label: 'qua.leadAuditor', value: (r) => r['lead_auditor'] as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('qua.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`quality/companies/${this.company.current()?.id}/audits`, { page: r.page, size: r.size });

  plan(): void {
    this.api.post<Row>(`quality/companies/${this.company.current()?.id}/audits`, { kind: this.kind, scope: this.scope,
      plannedDate: this.date }).subscribe({ next: (a) => this.open(a), error: (e) => this.notify.error(e) });
  }

  open(r: Row): void {
    this.router.navigate(['/quality/audits', r['id']]);
  }
}
