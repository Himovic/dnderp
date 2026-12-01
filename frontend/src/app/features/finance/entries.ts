import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Entry, FIN_TABS, today, yearStart } from './fin-api';

@Component({
  selector: 'erp-entries',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, DataTable, FormsModule, MatFormFieldModule, MatInputModule, MatButtonModule, RouterLink, TranslatePipe],
  template: `
    <erp-tab-nav base="finance" prefix="fin" [tabs]="tabs" />
    <div class="head">
      <h1>{{ 'fin.entries' | translate }}</h1>
      <a mat-flat-button routerLink="/finance/entries/new" data-testid="entry-new">{{ 'fin.newEntry' | translate }}</a>
    </div>
    <div class="filters">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.from' | translate }}</mat-label>
        <input matInput type="date" [ngModel]="from()" (ngModelChange)="from.set($event)" data-testid="entries-from" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.to' | translate }}</mat-label>
        <input matInput type="date" [ngModel]="to()" (ngModelChange)="to.set($event)" data-testid="entries-to" /></mat-form-field>
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="entries-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.head { display: flex; align-items: center; justify-content: space-between; } .filters { display: flex; gap: 12px; }`,
})
export class Entries {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = FIN_TABS;
  protected readonly from = signal(yearStart());
  protected readonly to = signal(`${new Date().getFullYear()}-12-31`);
  protected readonly key = computed(() => `${this.from()}|${this.to()}|${this.company.current()?.id}`);
  protected readonly columns: Column<Entry>[] = [
    { key: 'number', label: 'fin.number', value: (e) => e.number ?? '—' },
    { key: 'date', label: 'fin.date', value: (e) => e.date },
    { key: 'reference', label: 'fin.reference', value: (e) => e.reference ?? '' },
    { key: 'description', label: 'fin.description', value: (e) => e.description },
    { key: 'debit', label: 'fin.debit', value: (e) => amount(e.totalDebit) },
    { key: 'status', label: 'field.status', value: (e) => this.translate.instant('fin.status.' + e.status),
      status: (e) => String(e.status) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Entry>>('finance/entries', {
      companyId: this.company.current()?.id, from: this.from() || yearStart(), to: this.to() || today(),
      page: r.page, size: r.size,
    });

  open(e: Entry): void {
    this.router.navigate(['/finance/entries', e.id]);
  }
}
