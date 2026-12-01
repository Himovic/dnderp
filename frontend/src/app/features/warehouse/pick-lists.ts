import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { Row, WMS_TABS } from './warehouse.routes';

/** Pick lists (FEFO reservation) and cross-docking lists from a receiving dock (SCE-021). */
@Component({
  selector: 'erp-pick-lists',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatInputModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="warehouse" prefix="wms" [tabs]="tabs" />
    <erp-page-header [title]="'wms.picking' | translate" icon="shopping_basket" [subtitle]="'wms.pickingHint' | translate" />
    <section class="erp-card form">
      <mat-form-field appearance="outline"><mat-label>{{ 'wms.customerRef' | translate }}</mat-label>
        <input matInput [(ngModel)]="customerRef" data-testid="pl-customer" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'pur.item' | translate }}</mat-label>
        <input matInput [(ngModel)]="itemCode" data-testid="pl-item" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'field.pieces' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="quantity" data-testid="pl-qty" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'wms.dock' | translate }}</mat-label>
        <input matInput [(ngModel)]="dock" data-testid="pl-dock" /></mat-form-field>
      <mat-checkbox [(ngModel)]="crossDock" data-testid="pl-crossdock">{{ 'wms.crossDock' | translate }}</mat-checkbox>
      <button mat-flat-button (click)="create()" data-testid="pl-create">{{ 'common.new' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="pick-lists" (rowClick)="open($event)" />
    }
  `,
  styles: `.form { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin-bottom: 16px; }
    .small { width: 130px; }`,
})
export class PickLists {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly lookup = inject(Lookup);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = WMS_TABS;
  protected readonly key = computed(() => this.company.current()?.id);
  protected customerRef = '';
  protected itemCode = '';
  protected quantity: number | null = null;
  protected dock = 'QUAI-01';
  protected crossDock = false;
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'source', label: 'inv.source', value: (r) => `${r['source_type']} ${r['source_id']}` },
    { key: 'customer', label: 'wms.customerRef', value: (r) => (r['customer_ref'] as string) ?? '' },
    { key: 'lines', label: 'wms.lines', value: (r) => r['lines'] as number },
    { key: 'xd', label: 'wms.crossDock', value: (r) => (r['cross_dock'] ? '✓' : '') },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('wms.plStatus.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`warehouse/companies/${this.company.current()?.id}/pick-lists`, { page: r.page, size: r.size });

  async create(): Promise<void> {
    const companyId = this.company.current()?.id;
    try {
      const itemId = await this.lookup.item(this.itemCode);
      if (!itemId) {
        this.notify.error({ error: { detail: this.translate.instant('inv.unknownItem') } });
        return;
      }
      const dock = await firstValueFrom(this.api.get<Row>(`inventory/companies/${companyId}/locations/by-code`,
        { code: this.dock }));
      const pl = await firstValueFrom(this.api.post<Row>(`warehouse/companies/${companyId}/pick-lists`, {
        sourceType: 'Manual', sourceId: null, customerRef: this.customerRef || null, dockLocation: dock['id'],
        crossDockFrom: this.crossDock ? dock['id'] : null, lines: [{ itemId, qtyPrimary: this.quantity }],
      }));
      this.router.navigate(['/warehouse/picking', pl['id']]);
    } catch (e) {
      this.notify.error(e);
    }
  }

  open(r: Row): void {
    this.router.navigate(['/warehouse/picking', r['id']]);
  }
}
