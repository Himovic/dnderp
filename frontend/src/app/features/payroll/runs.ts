import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { PAY_TABS, Row } from './payroll.routes';

/** Payroll runs by month; variable elements of the month; computation (recomputable until validated). */
@Component({
  selector: 'erp-payroll-runs',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="payroll" prefix="pay" [tabs]="tabs" />
    <erp-page-header [title]="'pay.runs' | translate" icon="request_quote" [subtitle]="'pay.runsHint' | translate" />
    <section class="erp-card row">
      <input type="month" [(ngModel)]="period" data-testid="pay-period" />
      <input [(ngModel)]="matricule" [placeholder]="'hrm.matricule' | translate" data-testid="el-matricule" />
      <select [(ngModel)]="item" data-testid="el-item"><option value="OVERTIME">{{ 'pay.item.OVERTIME' | translate }}</option>
        <option value="BONUS">{{ 'pay.item.BONUS' | translate }}</option><option value="MEAL">{{ 'pay.item.MEAL' | translate }}</option>
        <option value="TRANSPORT">{{ 'pay.item.TRANSPORT' | translate }}</option></select>
      <input type="number" [(ngModel)]="value" [placeholder]="'pay.valueHint' | translate" data-testid="el-value" />
      <button mat-stroked-button (click)="element()" data-testid="el-add"><mat-icon>add</mat-icon>{{ 'pay.addElement' | translate }}</button>
      <button mat-flat-button (click)="compute()" data-testid="pay-compute"><mat-icon>calculate</mat-icon>{{ 'pay.compute' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="pay-table" (rowClick)="open($event)" />
    }
  `,
  styles: QUA_STYLES,
})
export class PayrollRuns {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = PAY_TABS;
  protected readonly reload = signal(0);
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.reload()}`);
  protected period = new Date().toISOString().slice(0, 7);
  protected matricule = '';
  protected item = 'OVERTIME';
  protected value: number | null = null;
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'period', label: 'pay.period', value: (r) => String(r['period']).slice(0, 7) },
    { key: 'hc', label: 'hrm.kpi.headcount', value: (r) => r['headcount'] as number },
    { key: 'gross', label: 'pay.gross', value: (r) => amount(r['gross_total']) },
    { key: 'net', label: 'pay.net', value: (r) => amount(r['net_total']) },
    { key: 'var', label: 'pay.variation', value: (r) => (r['variation_pct'] === null ? '' : `${r['variation_pct']} %`) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('pay.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) => this.api.get<Page<Row>>(`payroll/companies/${this.company.current()?.id}/runs`,
    { page: r.page, size: r.size });

  async element(): Promise<void> {
    try {
      const c = this.company.current()?.id;
      const p = await firstValueFrom(this.api.get<Page<Row>>(`hr/companies/${c}/employees`, { q: this.matricule, size: 5 }));
      const e = p.content.find((x) => x['matricule'] === this.matricule);
      const hourly = this.item === 'OVERTIME';
      await firstValueFrom(this.api.post(`payroll/companies/${c}/elements?period=${this.period}-01`, { employeeId: e?.['id'],
        itemCode: this.item, quantity: hourly ? this.value : null, amount: hourly ? null : this.value, comment: null }));
      this.notify.ok('pay.elementAdded');
    } catch (err) {
      this.notify.error(err);
    }
  }

  compute(): void {
    this.api.post<Row>(`payroll/companies/${this.company.current()?.id}/runs?period=${this.period}-01`).subscribe({
      next: (r) => this.open(r), error: (e) => this.notify.error(e) });
  }

  open(r: Row): void {
    this.router.navigate(['/payroll/runs', r['id']]);
  }
}
