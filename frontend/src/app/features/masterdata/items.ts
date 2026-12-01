import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { MdNav } from './md-nav';

export interface ItemRow {
  id: string;
  code: string;
  status: string;
  attributes: { nameFr: string; itemType: string; stockUom: string; catchWeight: boolean; storageCondition: string };
}

@Component({
  selector: 'erp-items',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MdNav, DataTable, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, FormsModule,
    RouterLink, TranslatePipe],
  template: `
    <erp-md-nav />
    <div class="head">
      <h1>{{ 'md.items' | translate }}</h1>
      <a mat-flat-button routerLink="/masterdata/items/new" data-testid="item-new">{{ 'common.new' | translate }}</a>
    </div>
    <div class="filters">
      <mat-form-field appearance="outline"><mat-label>{{ 'common.search' | translate }}</mat-label>
        <input matInput [ngModel]="q()" (ngModelChange)="q.set($event)" data-testid="items-search" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'field.status' | translate }}</mat-label>
        <mat-select [ngModel]="status()" (ngModelChange)="status.set($event)">
          <mat-option [value]="null">—</mat-option>
          @for (s of statuses; track s) { <mat-option [value]="s">{{ 'status.' + s | translate }}</mat-option> }
        </mat-select></mat-form-field>
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="items-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.head, .filters { display: flex; gap: 12px; align-items: center; justify-content: space-between; }
           .filters { justify-content: flex-start; }`,
})
export class Items {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly q = signal('');
  protected readonly status = signal<string | null>(null);
  protected readonly statuses = ['DRAFT', 'PENDING_VALIDATION', 'ACTIVE', 'BLOCKED'];
  protected readonly key = computed(() => `${this.q()}|${this.status()}|${this.company.current()?.id}`);
  protected readonly columns: Column<ItemRow>[] = [
    { key: 'code', label: 'field.code', value: (i) => i.code, sortable: true },
    { key: 'nameFr', label: 'field.name', value: (i) => i.attributes.nameFr, sortable: true },
    { key: 'type', label: 'field.type', value: (i) => i.attributes.itemType },
    { key: 'uom', label: 'field.stockUom', value: (i) => i.attributes.stockUom + (i.attributes.catchWeight ? ' + kg' : '') },
    { key: 'storage', label: 'field.storage', value: (i) => i.attributes.storageCondition },
    { key: 'status', label: 'field.status', value: (i) => this.translate.instant('status.' + i.status),
      status: (i) => String(i.status) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<ItemRow>>('masterdata/items', {
      companyId: this.company.current()?.id, q: this.q(), status: this.status(), page: r.page, size: r.size,
      sort: r.sort?.replace('nameFr', 'nameFr'),
    });

  open(i: ItemRow): void {
    this.router.navigate(['/masterdata/items', i.id]);
  }
}
