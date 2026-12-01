import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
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
import { INV_TABS, Row } from './inventory.routes';

/** Inter-site transfers (SCE-013): creation, then shipment and receipt on the detail page. */
@Component({
  selector: 'erp-transfers',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    <erp-page-header [title]="'inv.transfers' | translate" icon="swap_horiz" [subtitle]="'inv.transfersHint' | translate" />
    <section class="erp-card form">
      <mat-form-field appearance="outline"><mat-label>{{ 'inv.fromWarehouse' | translate }}</mat-label>
        <mat-select [(ngModel)]="fromWarehouse" data-testid="tr-from">
          @for (w of warehouses(); track w['id']) {
            <mat-option [value]="w['id']">{{ w['code'] }} — {{ w['name'] }}</mat-option>
          }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'inv.toLocation' | translate }}</mat-label>
        <input matInput [(ngModel)]="toLocation" data-testid="tr-to" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'pur.item' | translate }}</mat-label>
        <input matInput [(ngModel)]="itemCode" data-testid="tr-item" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'field.pieces' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="quantity" data-testid="tr-qty" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'inv.vehicle' | translate }}</mat-label>
        <input matInput [(ngModel)]="vehicle" data-testid="tr-vehicle" /></mat-form-field>
      <button mat-flat-button (click)="create()" data-testid="tr-create">{{ 'common.new' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="transfers-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.form { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin-bottom: 16px; }
    .small { width: 130px; }`,
})
export class Transfers {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly lookup = inject(Lookup);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = INV_TABS;
  protected readonly warehouses = signal<Row[]>([]);
  protected readonly key = computed(() => this.company.current()?.id);
  protected fromWarehouse = '';
  protected toLocation = '';
  protected itemCode = '';
  protected quantity: number | null = null;
  protected vehicle = '';
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'date', label: 'fin.date', value: (r) => String(r['created_at'] ?? '').substring(0, 10) },
    { key: 'vehicle', label: 'inv.vehicle', value: (r) => (r['vehicle'] as string) ?? '' },
    { key: 'by', label: 'inv.by', value: (r) => r['created_by'] as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('inv.trStatus.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`inventory/companies/${this.company.current()?.id}/transfers`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>('masterdata/warehouses', { companyId: c.id })
          .subscribe((w) => this.warehouses.set(w)));
      }
    });
  }

  async create(): Promise<void> {
    const companyId = this.company.current()?.id;
    try {
      const itemId = await this.lookup.item(this.itemCode);
      if (!itemId) {
        this.notify.error({ error: { detail: this.translate.instant('inv.unknownItem') } });
        return;
      }
      const loc = await firstValueFrom(this.api.get<Row>(`inventory/companies/${companyId}/locations/by-code`,
        { code: this.toLocation }));
      const t = await firstValueFrom(this.api.post<Row>(`inventory/companies/${companyId}/transfers`, {
        fromWarehouse: this.fromWarehouse, toLocation: loc['id'], vehicle: this.vehicle || null,
        lines: [{ itemId, qtyPrimary: this.quantity }],
      }));
      this.router.navigate(['/inventory/transfers', t['id']]);
    } catch (e) {
      this.notify.error(e);
    }
  }

  open(r: Row): void {
    this.router.navigate(['/inventory/transfers', r['id']]);
  }
}
