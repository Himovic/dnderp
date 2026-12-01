import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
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

/** Inspection lots: opened automatically on new lots under a plan, or manually on a lot (periodic control). */
@Component({
  selector: 'erp-inspections',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    <erp-page-header [title]="'qua.inspections' | translate" icon="fact_check" [subtitle]="'qua.inspectionsHint' | translate" />
    <section class="erp-card row">
      <input [(ngModel)]="lot" [placeholder]="'pur.lot' | translate" data-testid="insp-lot" />
      <select [(ngModel)]="plan" data-testid="insp-plan">
        @for (p of plans(); track p['id']) { <option [value]="p['id']">{{ p['code'] }} v{{ p['version'] }} — {{ p['name'] }}</option> }
      </select>
      <button mat-flat-button (click)="create()" data-testid="insp-create"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="insp-table" (rowClick)="open($event)" />
    }
  `,
  styles: QUA_STYLES,
})
export class Inspections {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly plans = signal<Row[]>([]);
  protected readonly key = computed(() => this.company.current()?.id);
  protected lot = '';
  protected plan = '';
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'lot', label: 'pur.lot', value: (r) => r['lot_number'] as string },
    { key: 'item', label: 'pur.item', value: (r) => `${r['item_code'] ?? ''} — ${r['item_name'] ?? ''}` },
    { key: 'origin', label: 'qua.origin', value: (r) => r['origin'] as string },
    { key: 'date', label: 'field.date', value: (r) => String(r['created_at'] ?? '').slice(0, 16).replace('T', ' ') },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('qua.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`quality/companies/${this.company.current()?.id}/inspections`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`quality/companies/${c.id}/plans`).subscribe({
          next: (p) => {
            this.plans.set(p.filter((x) => x['status'] === 'ACTIVE'));
            this.plan ||= (this.plans()[0]?.['id'] as string) ?? '';
          },
          error: () => undefined,
        }));
      }
    });
  }

  async create(): Promise<void> {
    try {
      const lotId = await findLot(this.api, this.company.current()?.id, this.lot);
      if (!lotId) {
        this.notify.error({ error: { code: 'NOT_FOUND' } });
        return;
      }
      const i = await firstValueFrom(this.api.post<Row>('quality/inspections', {}, { lotId, planId: this.plan }));
      this.router.navigate(['/quality/inspections', i['id']]);
    } catch (e) {
      this.notify.error(e);
    }
  }

  open(r: Row): void {
    this.router.navigate(['/quality/inspections', r['id']]);
  }
}
