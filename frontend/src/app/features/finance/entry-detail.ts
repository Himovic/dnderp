import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { StatusChip } from '../../shared/status-chip';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Account, Entry, EntryLine, FIN_TABS, today } from './fin-api';

/** Entry detail: validation by another accountant, reversal of a validated entry (immutability). */
@Component({
  selector: 'erp-entry-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusChip, TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="finance" prefix="fin" [tabs]="tabs" />
    @if (entry(); as e) {
      <h1>{{ e.number ?? ('fin.draft' | translate) }} — {{ e.description }}</h1>
      <p>
        <erp-status data-testid="entry-status" [status]="e.status" [label]="'fin.status.' + e.status | translate" /> ·
        {{ e.date }} · {{ e.reference }} · {{ 'fin.createdBy' | translate }} {{ e.createdBy }}
        @if (e.validatedBy) { · {{ 'fin.validatedBy' | translate }} {{ e.validatedBy }} }
      </p>
      <erp-simple-table [columns]="columns" [rows]="e.lines" testId="entry-lines" />
      <div class="actions">
        @if (e.status === 'DRAFT') {
          <button mat-flat-button (click)="validate()" data-testid="entry-validate">{{ 'fin.validate' | translate }}</button>
        }
        @if (e.status === 'VALIDATED' && !e.reversedBy) {
          <mat-form-field appearance="outline"><mat-label>{{ 'fin.reverseReason' | translate }}</mat-label>
            <input matInput [(ngModel)]="reason" data-testid="reverse-reason" /></mat-form-field>
          <button mat-stroked-button (click)="reverse()" data-testid="entry-reverse">{{ 'fin.reverse' | translate }}</button>
        }
      </div>
    }
  `,
  styles: `.actions { display: flex; gap: 12px; align-items: center; margin-top: 16px; }`,
})
export class EntryDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = FIN_TABS;
  protected readonly entry = signal<Entry | null>(null);
  private readonly accounts = signal<Map<string, Account>>(new Map());
  protected reason = '';
  protected readonly columns: SimpleColumn<EntryLine>[] = [
    { key: 'account', label: 'fin.account', value: (l) => this.accountLabel(l.accountId) },
    { key: 'description', label: 'fin.description', value: (l) => l.description ?? '' },
    { key: 'analytics', label: 'fin.costCenter', value: (l) => Object.keys(l.analytics ?? {}).join(', ') },
    { key: 'debit', label: 'fin.debit', value: (l) => l.debit, numeric: true },
    { key: 'credit', label: 'fin.credit', value: (l) => l.credit, numeric: true },
    { key: 'lettering', label: 'fin.lettering', value: (l) => l.lettering ?? '' },
  ];
  private readonly accountLabel = (id: string) => {
    const a = this.accounts().get(id);
    return a ? `${a.number} ${a.labelFr}` : id;
  };
  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Account[]>('finance/accounts', { companyId: c.id }).subscribe({
          next: (list) => this.accounts.set(new Map(list.map((a) => [a.id, a]))),
          error: () => undefined,
        }));
      }
    });
  }

  private load(id: string): void {
    this.api.get<Entry>(`finance/entries/${id}`).subscribe({
      next: (e) => this.entry.set(e),
      error: (e) => this.notify.error(e),
    });
  }

  validate(): void {
    this.api.post<Entry>(`finance/entries/${this.id()}/validate`).subscribe({
      next: (e) => { this.entry.set(e); this.notify.ok('fin.validated'); },
      error: (e) => this.notify.error(e),
    });
  }

  reverse(): void {
    this.api.post<Entry>(`finance/entries/${this.id()}/reverse`, { date: today(), reason: this.reason }).subscribe({
      next: (e) => { this.notify.ok('fin.reversed'); this.router.navigate(['/finance/entries', e.id]); },
      error: (e) => this.notify.error(e),
    });
  }
}
