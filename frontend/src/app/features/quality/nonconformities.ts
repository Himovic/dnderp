import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row, findLot } from './quality.routes';

/** Non-conformities: declaration (the lot is isolated at once), list by status. */
@Component({
  selector: 'erp-nonconformities',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    <erp-page-header [title]="'qua.nonconformities' | translate" icon="report" [subtitle]="'qua.ncHint' | translate" />
    <section class="erp-card row">
      <input class="grow" [(ngModel)]="title" [placeholder]="'qua.title' | translate" data-testid="nc-title" />
      <input [(ngModel)]="lot" [placeholder]="'pur.lot' | translate" data-testid="nc-lot" />
      <select [(ngModel)]="severity" data-testid="nc-severity">
        @for (s of severities; track s) { <option [value]="s">{{ 'qua.severity.' + s | translate }}</option> }
      </select>
      <input class="grow" [(ngModel)]="description" [placeholder]="'qua.description' | translate" data-testid="nc-description" />
      <button mat-flat-button (click)="declare()" data-testid="nc-declare"><mat-icon>report</mat-icon>{{ 'qua.declareNc' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="nc-table" (rowClick)="open($event)" />
    }
  `,
  styles: QUA_STYLES,
})
export class NonConformities {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly severities = ['MINOR', 'MAJOR', 'CRITICAL'];
  protected readonly key = computed(() => this.company.current()?.id);
  protected title = '';
  protected lot = '';
  protected severity = 'MAJOR';
  protected description = '';
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'title', label: 'qua.title', value: (r) => r['title'] as string },
    { key: 'source', label: 'qua.origin', value: (r) => r['source'] as string },
    { key: 'lot', label: 'pur.lot', value: (r) => (r['lot_number'] as string) ?? '' },
    { key: 'severity', label: 'qua.severityLabel', value: (r) => this.translate.instant('qua.severity.' + r['severity']) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('qua.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`quality/companies/${this.company.current()?.id}/nonconformities`, { page: r.page, size: r.size });

  async declare(): Promise<void> {
    try {
      const company = this.company.current()?.id;
      const lotId = this.lot ? await findLot(this.api, company, this.lot) : null;
      if (this.lot && !lotId) {
        this.notify.error({ error: { code: 'NOT_FOUND' } });
        return;
      }
      const nc = await firstValueFrom(this.api.post<Row>(`quality/companies/${company}/nonconformities`, {
        source: 'INTERNAL', lotId, title: this.title, description: this.description || null, severity: this.severity }));
      this.router.navigate(['/quality/nonconformities', nc['id']]);
    } catch (e) {
      this.notify.error(e);
    }
  }

  open(r: Row): void {
    this.router.navigate(['/quality/nonconformities', r['id']]);
  }
}
