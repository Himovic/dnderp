import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { INV_TABS, Row } from './inventory.routes';

/** Cycle counts (SCE-014) and annual inventory (SCE-022): the book quantities are frozen when the count opens. */
@Component({
  selector: 'erp-counts',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatInputModule,
    MatSelectModule, TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    <erp-page-header [title]="'inv.counts' | translate" icon="fact_check" [subtitle]="'inv.countsHint' | translate" />
    <section class="erp-card form">
      <mat-form-field appearance="outline"><mat-label>{{ 'inv.warehouse' | translate }}</mat-label>
        <mat-select [(ngModel)]="warehouse" data-testid="count-warehouse">
          @for (w of warehouses(); track w['id']) {
            <mat-option [value]="w['id']">{{ w['code'] }} — {{ w['name'] }}</mat-option>
          }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'inv.zone' | translate }}</mat-label>
        <input matInput [(ngModel)]="zone" data-testid="count-zone" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'inv.kind' | translate }}</mat-label>
        <mat-select [(ngModel)]="kind" data-testid="count-kind">
          <mat-option value="CYCLE">{{ 'inv.countKind.CYCLE' | translate }}</mat-option>
          <mat-option value="ANNUAL">{{ 'inv.countKind.ANNUAL' | translate }}</mat-option>
        </mat-select></mat-form-field>
      <mat-checkbox [(ngModel)]="blind" data-testid="count-blind">{{ 'inv.blind' | translate }}</mat-checkbox>
      <button mat-flat-button (click)="open()" data-testid="count-open">{{ 'inv.openCount' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="counts-table" (rowClick)="show($event)" />
    }
  `,
  styles: `.form { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin-bottom: 16px; }
    .small { width: 150px; }`,
})
export class Counts {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = INV_TABS;
  protected readonly warehouses = signal<Row[]>([]);
  protected readonly key = computed(() => this.company.current()?.id);
  protected warehouse = '';
  protected zone = '';
  protected kind = 'CYCLE';
  protected blind = true;
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'kind', label: 'inv.kind', value: (r) => this.translate.instant('inv.countKind.' + r['kind']) },
    { key: 'zone', label: 'inv.zone', value: (r) => (r['zone_code'] as string) ?? '' },
    { key: 'progress', label: 'inv.progress', value: (r) => `${r['counted']} / ${r['lines']}` },
    { key: 'by', label: 'inv.by', value: (r) => r['created_by'] as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('inv.countStatus.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`inventory/companies/${this.company.current()?.id}/counts`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>('masterdata/warehouses', { companyId: c.id })
          .subscribe((w) => this.warehouses.set(w)));
      }
    });
  }

  open(): void {
    this.api.post<Row>(`inventory/companies/${this.company.current()?.id}/counts`, { warehouseId: this.warehouse,
      zoneCode: this.zone || null, kind: this.kind, blind: this.blind }).subscribe({
      next: (c) => this.router.navigate(['/inventory/counts', c['id']]),
      error: (e) => this.notify.error(e),
    });
  }

  show(r: Row): void {
    this.router.navigate(['/inventory/counts', r['id']]);
  }
}
