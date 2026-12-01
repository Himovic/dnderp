import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

@Component({
  selector: 'erp-requisitions',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, DataTable, FormsModule, MatButtonModule, MatSlideToggleModule, RouterLink, TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    <div class="head">
      <h1>{{ 'pur.requisitions' | translate }}</h1>
      <a mat-flat-button routerLink="/purchasing/requisitions/new" data-testid="requisition-new">{{ 'pur.newRequisition' | translate }}</a>
    </div>
    <mat-slide-toggle [ngModel]="mine()" (ngModelChange)="mine.set($event)">{{ 'pur.mine' | translate }}</mat-slide-toggle>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="requisitions-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.head { display: flex; align-items: center; justify-content: space-between; }`,
})
export class Requisitions {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = PUR_TABS;
  protected readonly mine = signal(false);
  protected readonly key = computed(() => `${this.mine()}|${this.company.current()?.id}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'description', label: 'fin.description', value: (r) => r['description'] as string },
    { key: 'requester', label: 'pur.requester', value: (r) => r['requester'] as string },
    { key: 'cc', label: 'fin.costCenter', value: (r) => r['cost_center'] as string },
    { key: 'total', label: 'fin.amount', value: (r) => amount(r['estimated_total']) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('pur.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`purchasing/companies/${this.company.current()?.id}/requisitions`,
      { mine: this.mine(), page: r.page, size: r.size });

  open(r: Row): void {
    this.router.navigate(['/purchasing/requisitions', r['id']]);
  }
}
