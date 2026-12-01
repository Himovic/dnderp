import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { INV_TABS, Row, qty } from './inventory.routes';

/** Lots with their quality status; a lot opens its traceability (D03). */
@Component({
  selector: 'erp-lots',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonToggleModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    <erp-page-header [title]="'inv.lots' | translate" icon="qr_code_2" [subtitle]="'inv.lotsHint' | translate" />
    <div class="filters">
      <mat-form-field appearance="outline"><mat-label>{{ 'pur.lot' | translate }}</mat-label>
        <input matInput [ngModel]="q()" (ngModelChange)="q.set($event)" data-testid="lot-search" /></mat-form-field>
      <mat-button-toggle-group [value]="status()" (change)="status.set($event.value)" data-testid="lot-status-filter">
        <mat-button-toggle value="">{{ 'inv.all' | translate }}</mat-button-toggle>
        @for (s of statuses; track s) {
          <mat-button-toggle [value]="s" [attr.data-testid]="'lot-status-' + s">{{ 'inv.lotStatus.' + s | translate }}</mat-button-toggle>
        }
      </mat-button-toggle-group>
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="lots-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.filters { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; margin-bottom: 8px; }`,
})
export class Lots {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = INV_TABS;
  protected readonly statuses = ['AVAILABLE', 'QUARANTINE', 'BLOCKED', 'NC'];
  protected readonly q = signal('');
  protected readonly status = signal('');
  protected readonly key = computed(() => `${this.company.current()?.id}/${this.q()}/${this.status()}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'lot', label: 'pur.lot', value: (r) => r['lot_number'] as string },
    { key: 'item', label: 'pur.item', value: (r) => `${r['item_code'] ?? ''} — ${r['item_name'] ?? ''}` },
    { key: 'expiry', label: 'inv.expiry', value: (r) => (r['expiry_date'] as string) ?? '' },
    { key: 'origin', label: 'inv.origin', value: (r) => `${r['origin_type']} ${r['origin_ref'] ?? ''}` },
    { key: 'qty', label: 'field.pieces', value: (r) => qty(r['qty_primary']) },
    { key: 'weight', label: 'field.realWeight', value: (r) => qty(r['qty_secondary']) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('inv.lotStatus.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`inventory/companies/${this.company.current()?.id}/lots`,
      { page: r.page, size: r.size, q: this.q() || undefined, status: this.status() || undefined });

  open(r: Row): void {
    this.router.navigate(['/inventory/lots', r['id']]);
  }
}
