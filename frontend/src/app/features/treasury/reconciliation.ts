import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { BankAccount, TRS_TABS } from './treasury.routes';

interface BankLine {
  id: string;
  operation_date: string;
  label: string;
  reference: string | null;
  amount: number;
}

interface LedgerLine {
  entryNumber: string;
  date: string;
  description: string;
  debit: number;
  credit: number;
}

interface Report {
  ledgerBalance: number;
  bankBalance: number;
  reconciled: boolean;
  unmatchedBank: BankLine[];
  unmatchedLedger: LedgerLine[];
}

/** Statement import with automatic reconciliation, then exception handling and the reconciliation statement. */
@Component({
  selector: 'erp-reconciliation',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="treasury" prefix="trs" [tabs]="tabs" />
    <h1>{{ 'trs.reconciliation' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'trs.bankAccount' | translate }}</mat-label>
        <mat-select [(ngModel)]="bankAccount" (ngModelChange)="refresh()" data-testid="rec-bank">
          @for (a of accounts(); track a.id) { <mat-option [value]="a.id">{{ a.code }} — {{ a.bank_name }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'trs.format' | translate }}</mat-label>
        <mat-select [(ngModel)]="format" data-testid="rec-format">
          @for (f of formats(); track f.code) { <mat-option [value]="f.code">{{ f.label }}</mat-option> }
        </mat-select></mat-form-field>
      <input type="file" accept=".csv,.txt" (change)="upload($event)" data-testid="statement-file" />
    </div>
    @if (imported(); as i) {
      <p data-testid="import-result">{{ 'trs.importResult' | translate: { lines: i.lines, matched: i.matched } }}</p>
    }
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'trs.asOf' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="asOf" /></mat-form-field>
      <button mat-stroked-button (click)="refresh()" data-testid="rec-refresh">{{ 'fin.run' | translate }}</button>
    </div>
    @if (report(); as r) {
      <p>{{ 'trs.ledgerBalance' | translate }} <b data-testid="ledger-balance">{{ fmt(r.ledgerBalance) }}</b> ·
        {{ 'trs.bankBalance' | translate }} <b data-testid="bank-balance">{{ fmt(r.bankBalance) }}</b> ·
        <span data-testid="reconciled">{{ (r.reconciled ? 'trs.reconciled' : 'trs.notReconciled') | translate }}</span></p>
      <h2>{{ 'trs.unmatchedBank' | translate }}</h2>
      <table class="lines" data-testid="unmatched-bank">
        @for (l of r.unmatchedBank; track l.id) {
          <tr data-testid="unmatched-bank-line">
            <td>{{ l.operation_date }}</td><td>{{ l.label }}</td><td>{{ l.reference }}</td>
            <td class="num">{{ fmt(l.amount) }}</td>
            <td><input [(ngModel)]="costCenter" placeholder="CC" size="6" data-testid="fees-cc" />
              <button mat-button (click)="bookFees(l)" data-testid="book-fees">{{ 'trs.bookFees' | translate }}</button></td>
          </tr>
        }
      </table>
      <h2>{{ 'trs.unmatchedLedger' | translate }}</h2>
      <erp-simple-table [columns]="ledgerColumns" [rows]="r.unmatchedLedger" testId="unmatched-ledger" />
    }
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; } .lines td { padding: 4px 8px; }
    .num { text-align: end; }`,
})
export class Reconciliation {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = TRS_TABS;
  protected readonly fmt = amount;
  protected readonly accounts = signal<BankAccount[]>([]);
  protected readonly formats = signal<{ code: string; label: string }[]>([]);
  protected readonly imported = signal<{ lines: number; matched: number } | null>(null);
  protected readonly report = signal<Report | null>(null);
  protected bankAccount = '';
  protected format = 'GENERIC_SIGNED';
  protected asOf = `${new Date().getFullYear()}-12-31`;
  protected costCenter = '';
  protected readonly ledgerColumns: SimpleColumn<LedgerLine>[] = [
    { key: 'date', label: 'fin.date', value: (l) => l.date },
    { key: 'number', label: 'fin.number', value: (l) => l.entryNumber },
    { key: 'description', label: 'fin.description', value: (l) => l.description },
    { key: 'debit', label: 'fin.debit', value: (l) => l.debit, numeric: true },
    { key: 'credit', label: 'fin.credit', value: (l) => l.credit, numeric: true },
  ];

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.init());
      }
    });
  }

  private init(): void {
    const c = this.company.current();
    if (c) {
      this.api.get<BankAccount[]>(`treasury/companies/${c.id}/bank-accounts`).subscribe({
        next: (a) => { this.accounts.set(a); this.bankAccount = a[0]?.id ?? ''; this.refresh(); },
        error: () => undefined,
      });
    }
    this.api.get<{ code: string; label: string }[]>('treasury/statement-formats')
      .subscribe({ next: (f) => this.formats.set(f), error: () => undefined });
  }

  upload(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) {
      return;
    }
    this.api.upload<{ lines: number; matched: number }>(`treasury/bank-accounts/${this.bankAccount}/statements`, file,
      { format: this.format }).subscribe({
      next: (r) => { this.imported.set(r); this.refresh(); },
      error: (e) => this.notify.error(e),
    });
  }

  refresh(): void {
    if (!this.bankAccount) {
      return;
    }
    this.api.get<Report>(`treasury/bank-accounts/${this.bankAccount}/reconciliation`, { asOf: this.asOf })
      .subscribe({ next: (r) => this.report.set(r), error: (e) => this.notify.error(e) });
  }

  bookFees(line: BankLine): void {
    this.api.post(`treasury/statement-lines/${line.id}/book-fees`, {}, { costCenter: this.costCenter }).subscribe({
      next: () => { this.notify.ok('trs.feesBooked'); this.refresh(); },
      error: (e) => this.notify.error(e),
    });
  }
}
