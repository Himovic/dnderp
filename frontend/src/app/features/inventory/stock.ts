import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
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
import { INV_TABS, Row, qty } from './inventory.routes';

/** Stock by item × lot × location in dual units (pieces and real weight), FEFO order. */
@Component({
  selector: 'erp-stock',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    <erp-page-header [title]="'inv.stock' | translate" icon="warehouse" [subtitle]="'inv.stockHint' | translate" />
    <div class="filters">
      <mat-form-field appearance="outline"><mat-label>{{ 'pur.item' | translate }}</mat-label>
        <input matInput [(ngModel)]="itemCode" (keyup.enter)="apply()" data-testid="stock-item" /></mat-form-field>
      <button mat-stroked-button (click)="apply()" data-testid="stock-filter">{{ 'common.search' | translate }}</button>
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="stock-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.filters { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }`,
})
export class Stock {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly lookup = inject(Lookup);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = INV_TABS;
  protected itemCode = '';
  private readonly itemId = signal<string | null>(null);
  protected readonly key = computed(() => `${this.company.current()?.id}/${this.itemId()}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'item', label: 'pur.item', value: (r) => `${r['item_code'] ?? ''} — ${r['item_name'] ?? ''}` },
    { key: 'lot', label: 'pur.lot', value: (r) => r['lot_number'] as string },
    { key: 'expiry', label: 'inv.expiry', value: (r) => (r['expiry_date'] as string) ?? '' },
    { key: 'location', label: 'inv.location', value: (r) => r['location_code'] as string },
    { key: 'qty', label: 'field.pieces', value: (r) => qty(r['qty_primary']) },
    { key: 'weight', label: 'field.realWeight', value: (r) => qty(r['qty_secondary']) },
    { key: 'free', label: 'inv.free', value: (r) => qty(r['free_primary']) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('inv.lotStatus.' + r['lot_status']),
      status: (r) => String(r['lot_status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`inventory/companies/${this.company.current()?.id}/stock`,
      { page: r.page, size: r.size, itemId: this.itemId() ?? undefined });

  async apply(): Promise<void> {
    if (!this.itemCode.trim()) {
      this.itemId.set(null);
      return;
    }
    const id = await this.lookup.item(this.itemCode);
    if (!id) {
      this.notify.error({ error: { detail: this.translate.instant('inv.unknownItem') } });
      return;
    }
    this.itemId.set(id);
  }

  open(r: Row): void {
    this.router.navigate(['/inventory/lots', r['lot_id']]);
  }
}
