import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { PRD_TABS, Row } from './production.routes';

/** BOMs (assembly and cutting) with their standard yields; validation by another user than the author. */
@Component({
  selector: 'erp-boms',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, SimpleTable, StatusChip, MatButtonModule, TranslatePipe],
  template: `
    <erp-tab-nav base="production" prefix="prd" [tabs]="tabs" />
    <erp-page-header [title]="'prd.boms' | translate" icon="account_tree" [subtitle]="'prd.bomsHint' | translate" />
    @for (b of boms(); track b['id']) {
      <section class="erp-card bom" data-testid="bom">
        <header><strong>{{ b['code'] }} v{{ b['version'] }} — {{ b['name'] }}</strong>
          <erp-status [status]="b['status']" [label]="'prd.bomStatus.' + b['status'] | translate" />
          <span class="muted">{{ 'prd.kind.' + b['kind'] | translate }} · {{ b['item_code'] }}</span>
          @if (b['status'] === 'DRAFT') { <button mat-stroked-button (click)="validate(b)" data-testid="bom-validate">{{ 'sal.validate' | translate }}</button> }
          <button mat-button (click)="show(b)">{{ 'prd.details' | translate }}</button></header>
        @if (detail()?.['id'] === b['id']) {
          <erp-simple-table [columns]="columns" [rows]="lines()" testId="bom-lines" />
        }
      </section>
    }
  `,
  styles: `.bom { padding: 12px 16px; margin-bottom: 10px; } header { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }
    .muted { color: var(--mat-sys-on-surface-variant); }`,
})
export class Boms {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = PRD_TABS;
  protected readonly boms = signal<Row[]>([]);
  protected readonly detail = signal<Row | null>(null);
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'role', label: 'prd.role', value: (l) => l['role'] },
    { key: 'item', label: 'pur.item', value: (l) => l['item_code'] ?? '—' },
    { key: 'qty', label: 'prd.qtyPerBase', value: (l) => l['qty_per_base'] },
    { key: 'ratio', label: 'prd.ratio', value: (l) => (l['weight_ratio'] ? `${Number(l['weight_ratio']) * 100} %` : '') },
    { key: 'share', label: 'prd.costShare', value: (l) => (l['cost_share'] ? `${Number(l['cost_share']) * 100} %` : '') },
  ];

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    this.api.get<Row[]>(`production/companies/${this.company.current()?.id}/boms`).subscribe({
      next: (b) => this.boms.set(b), error: (e) => this.notify.error(e) });
  }

  protected lines(): Row[] {
    return (this.detail()?.['lines'] as Row[]) ?? [];
  }

  show(b: Row): void {
    this.api.get<Row>(`production/boms/${b['id']}`).subscribe((d) => this.detail.set(d));
  }

  validate(b: Row): void {
    this.api.post<Row>(`production/boms/${b['id']}/validate`).subscribe({ next: () => this.load(),
      error: (e) => this.notify.error(e) });
  }
}
