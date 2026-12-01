import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { PRD_TABS, Row } from './production.routes';

/** Production orders: creation from a validated BOM, then the order page drives launch to closing. */
@Component({
  selector: 'erp-production-orders',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule,
    MatSelectModule, TranslatePipe],
  template: `
    <erp-tab-nav base="production" prefix="prd" [tabs]="tabs" />
    <erp-page-header [title]="'prd.orders' | translate" icon="precision_manufacturing" [subtitle]="'prd.ordersHint' | translate" />
    <section class="erp-card form">
      <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'prd.bom' | translate }}</mat-label>
        <mat-select [(ngModel)]="bom" data-testid="of-bom">
          @for (b of boms(); track b['id']) { <mat-option [value]="b['id']">{{ b['code'] }} — {{ b['name'] }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'prd.qty' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="quantity" data-testid="of-qty" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'fin.costCenter' | translate }}</mat-label>
        <input matInput [(ngModel)]="costCenter" data-testid="of-cc" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'prd.subcontractor' | translate }}</mat-label>
        <input matInput [(ngModel)]="subcontractor" data-testid="of-subcontractor" /></mat-form-field>
      @if (subcontractor) {
        <mat-form-field appearance="outline" class="small"><mat-label>{{ 'prd.servicePrice' | translate }}</mat-label>
          <input matInput type="number" [(ngModel)]="servicePrice" data-testid="of-service-price" /></mat-form-field>
      }
      <button mat-flat-button (click)="create()" data-testid="of-create"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="of-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.form { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin-bottom: 16px; }
    .grow { flex: 1; min-width: 260px; } .small { width: 140px; }`,
})
export class ProductionOrders {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = PRD_TABS;
  protected readonly boms = signal<Row[]>([]);
  protected readonly key = computed(() => this.company.current()?.id);
  protected bom = '';
  protected quantity: number | null = null;
  protected costCenter = '';
  protected subcontractor = '';
  protected servicePrice: number | null = null;
  private readonly lookup = inject(Lookup);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (o) => o['number'] as string },
    { key: 'item', label: 'pur.item', value: (o) => `${o['item_code'] ?? ''} — ${o['item_name'] ?? ''}` },
    { key: 'qty', label: 'prd.qty', value: (o) => qty(o['qty_planned']) },
    { key: 'start', label: 'prd.start', value: (o) => o['planned_start'] as string },
    { key: 'yield', label: 'prd.yield', value: (o) => (o['yield_pct'] ? `${qty(o['yield_pct'])} %` : '') },
    { key: 'status', label: 'field.status', value: (o) => this.translate.instant('prd.status.' + o['status']),
      status: (o) => String(o['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`production/companies/${this.company.current()?.id}/orders`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`production/companies/${c.id}/boms`).subscribe({
          next: (b) => this.boms.set(b.filter((x) => x['status'] === 'ACTIVE')), error: () => undefined }));
      }
    });
  }

  async create(): Promise<void> {
    const company = this.company.current()?.id;
    const body: Row = { bomId: this.bom, qty: this.quantity, start: null, costCenter: this.costCenter || null };
    let path = `production/companies/${company}/orders`;
    if (this.subcontractor) {
      const subcontractorId = await this.lookup.partner(this.subcontractor);
      if (!subcontractorId) {
        this.notify.error({ error: { code: 'NOT_FOUND' } });
        return;
      }
      Object.assign(body, { subcontractorId, serviceUnitPrice: this.servicePrice });
      path = `production/companies/${company}/subcontract-orders`;
    }
    this.api.post<Row>(path, body).subscribe({
      next: (o) => this.router.navigate(['/production/orders', o['id']]), error: (e) => this.notify.error(e) });
  }

  open(o: Row): void {
    this.router.navigate(['/production/orders', o['id']]);
  }
}
