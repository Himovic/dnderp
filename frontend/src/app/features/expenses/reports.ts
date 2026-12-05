import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { EXP_TABS, Row } from './expenses.routes';

/** My expense reports (creation) or all reports of the company, filtered by status. */
@Component({
  selector: 'erp-expense-reports',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="expenses" prefix="exp" [tabs]="tabs" />
    <erp-page-header [title]="(mine() ? 'exp.mine' : 'exp.all') | translate" icon="receipt" />
    <section class="erp-card row">
      @if (mine()) {
        <input class="grow" [(ngModel)]="title" [placeholder]="'exp.title' | translate" data-testid="exp-title" />
        <button mat-flat-button (click)="create()" data-testid="exp-create"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
      } @else {
        <select [ngModel]="status()" (ngModelChange)="status.set($event)" data-testid="exp-status-filter">
          <option value="">—</option>
          @for (s of statuses; track s) { <option [value]="s">{{ 'exp.status.' + s | translate }}</option> }
        </select>
      }
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="exp-table" (rowClick)="open($event)" />
    }
  `,
  styles: QUA_STYLES,
})
export class ExpenseReports {
  readonly mine = input(true);
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = EXP_TABS;
  protected readonly statuses = ['DRAFT', 'SUBMITTED', 'APPROVED', 'CHECKED', 'PAID', 'REJECTED'];
  protected readonly status = signal('');
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.mine()}-${this.status()}`);
  protected title = '';
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'title', label: 'exp.title', value: (r) => r['title'] as string },
    { key: 'by', label: 'exp.employee', value: (r) => r['created_by'] as string },
    { key: 'total', label: 'fin.amount', value: (r) => amount(r['total']) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('exp.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) => this.api.get<Page<Row>>(`expenses/companies/${this.company.current()?.id}/reports`,
    { mine: this.mine(), status: this.status() || undefined, page: r.page, size: r.size });

  create(): void {
    this.api.post<Row>(`expenses/companies/${this.company.current()?.id}/reports`, { title: this.title }).subscribe({
      next: (r) => this.open(r), error: (e) => this.notify.error(e) });
  }

  open(r: Row): void {
    this.router.navigate(['/expenses/reports', r['id']]);
  }
}
