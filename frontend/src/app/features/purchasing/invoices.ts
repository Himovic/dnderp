import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

@Component({
  selector: 'erp-invoices',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, DataTable, FormsModule, MatButtonToggleModule, TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    <h1>{{ 'pur.invoices' | translate }}</h1>
    <mat-button-toggle-group [ngModel]="status()" (ngModelChange)="status.set($event)">
      <mat-button-toggle value="RECORDED">{{ 'pur.status.RECORDED' | translate }}</mat-button-toggle>
      <mat-button-toggle value="APPROVED">{{ 'pur.status.APPROVED' | translate }}</mat-button-toggle>
      <mat-button-toggle value="">{{ 'pur.all' | translate }}</mat-button-toggle>
    </mat-button-toggle-group>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="invoices-table" (rowClick)="open($event)" />
    }
  `,
})
export class Invoices {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = PUR_TABS;
  protected readonly status = signal('RECORDED');
  protected readonly key = computed(() => `${this.status()}|${this.company.current()?.id}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (i) => i['number'] as string },
    { key: 'supplierNumber', label: 'pur.supplierInvoice', value: (i) => i['supplier_number'] as string },
    { key: 'date', label: 'fin.date', value: (i) => i['invoice_date'] as string },
    { key: 'due', label: 'pur.dueDate', value: (i) => i['due_date'] as string },
    { key: 'gross', label: 'fin.amount', value: (i) => amount(i['gross']) },
    { key: 'match', label: 'pur.matching', value: (i) => this.translate.instant('pur.match.' + i['match_status']) },
    { key: 'status', label: 'field.status', value: (i) => this.translate.instant('pur.status.' + i['status']),
      status: (i) => String(i['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`purchasing/companies/${this.company.current()?.id}/invoices`,
      { status: this.status(), page: r.page, size: r.size });

  open(i: Row): void {
    this.router.navigate(['/purchasing/invoices', i['id']]);
  }
}
