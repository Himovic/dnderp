import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { FIN_TABS } from './fin-api';

interface Period {
  id: string;
  number: number;
  startDate: string;
  endDate: string;
  status: string;
  closedModules: string;
}

interface ClosingReport {
  status: string;
  checks: { code: string; passed: boolean; blocking: boolean; details: string }[];
  delayDays: number | null;
}

/** Monthly closing: check-list (blocking controls contributed by every module) and period status. */
@Component({
  selector: 'erp-closing',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, SimpleTable, MatButtonModule, TranslatePipe],
  template: `
    <erp-tab-nav base="finance" prefix="fin" [tabs]="tabs" />
    <h1>{{ 'fin.closing' | translate }}</h1>
    <table class="periods" data-testid="periods">
      @for (p of periods(); track p.id) {
        <tr>
          <td>{{ p.number }}</td><td>{{ p.startDate }} → {{ p.endDate }}</td>
          <td [attr.data-testid]="'period-status-' + p.number">{{ 'fin.period.' + p.status | translate }}</td>
          <td>{{ p.closedModules }}</td>
          <td>@if (p.status !== 'CLOSED') {
            <button mat-stroked-button (click)="close(p)" [attr.data-testid]="'period-close-' + p.number">
              {{ 'fin.closePeriod' | translate }}</button>
          }</td>
        </tr>
      }
    </table>
    @if (report(); as r) {
      <h2 data-testid="closing-status">{{ 'fin.closingResult' | translate }} : {{ r.status }}</h2>
      <erp-simple-table [columns]="checkColumns" [rows]="r.checks" testId="closing-checks" />
    }
  `,
  styles: `.periods td { padding: 4px 10px; }`,
})
export class Closing {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = FIN_TABS;
  protected readonly periods = signal<Period[]>([]);
  protected readonly report = signal<ClosingReport | null>(null);
  protected readonly checkColumns: SimpleColumn<ClosingReport['checks'][number]>[] = [
    { key: 'code', label: 'fin.control', value: (c) => c.code },
    { key: 'passed', label: 'fin.result', value: (c) => this.translate.instant(c.passed ? 'fin.ok' : 'fin.ko') },
    { key: 'blocking', label: 'fin.blocking', value: (c) => (c.blocking ? '●' : '') },
    { key: 'details', label: 'fin.details', value: (c) => c.details },
  ];

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    const c = this.company.current();
    if (c) {
      this.api.get<Period[]>('finance/periods', { companyId: c.id }).subscribe({
        next: (p) => this.periods.set(p), error: (e) => this.notify.error(e),
      });
    }
  }

  close(p: Period): void {
    this.api.post<ClosingReport>(`finance/periods/${p.id}/close`).subscribe({
      next: (r) => { this.report.set(r); this.load(); },
      error: (e) => this.notify.error(e),
    });
  }
}
