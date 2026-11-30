import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Entry, FIN_TABS, today } from './fin-api';

interface LineDraft {
  account: string;
  partner: string;
  description: string;
  debit: number | null;
  credit: number | null;
  costCenter: string;
}

/** Manual entry (draft): balanced, analytic where required; validated by another accountant. */
@Component({
  selector: 'erp-entry-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, FormsModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatIconModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="finance" prefix="fin" [tabs]="tabs" />
    <h1>{{ 'fin.newEntry' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.journal' | translate }}</mat-label>
        <mat-select [(ngModel)]="journal" data-testid="entry-journal">
          @for (j of journals(); track j.code) { <mat-option [value]="j.code">{{ j.code }} — {{ j.label }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.date' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="date" data-testid="entry-date" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.reference' | translate }}</mat-label>
        <input matInput [(ngModel)]="reference" data-testid="entry-reference" /></mat-form-field>
      <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'fin.description' | translate }}</mat-label>
        <input matInput [(ngModel)]="description" data-testid="entry-description" /></mat-form-field>
    </div>
    <table class="lines">
      <thead><tr>
        <th>{{ 'fin.account' | translate }}</th><th>{{ 'fin.partner' | translate }}</th>
        <th>{{ 'fin.description' | translate }}</th><th>{{ 'fin.debit' | translate }}</th>
        <th>{{ 'fin.credit' | translate }}</th><th>{{ 'fin.costCenter' | translate }}</th><th></th>
      </tr></thead>
      <tbody>
        @for (l of lines(); track $index; let i = $index) {
          <tr data-testid="entry-line">
            <td><input [(ngModel)]="l.account" [attr.data-testid]="'line-account-' + i" size="8" /></td>
            <td><input [(ngModel)]="l.partner" [attr.data-testid]="'line-partner-' + i" size="10" /></td>
            <td><input [(ngModel)]="l.description" size="20" /></td>
            <td><input type="number" [(ngModel)]="l.debit" (ngModelChange)="touch()" [attr.data-testid]="'line-debit-' + i" /></td>
            <td><input type="number" [(ngModel)]="l.credit" (ngModelChange)="touch()" [attr.data-testid]="'line-credit-' + i" /></td>
            <td><input [(ngModel)]="l.costCenter" [attr.data-testid]="'line-cc-' + i" size="6" /></td>
            <td><button mat-icon-button (click)="remove(i)"><mat-icon>delete</mat-icon></button></td>
          </tr>
        }
      </tbody>
      <tfoot><tr>
        <td colspan="3"><button mat-button (click)="add()" data-testid="line-add">{{ 'fin.addLine' | translate }}</button></td>
        <td class="num" data-testid="total-debit">{{ fmt(totals().debit) }}</td>
        <td class="num" data-testid="total-credit">{{ fmt(totals().credit) }}</td>
        <td colspan="2" [class.ko]="!balanced()">{{ (balanced() ? 'fin.balanced' : 'fin.unbalanced') | translate }}</td>
      </tr></tfoot>
    </table>
    <button mat-flat-button (click)="save()" [disabled]="saving()" data-testid="entry-save">{{ 'common.save' | translate }}</button>
  `,
  styles: `
    .row { display: flex; gap: 12px; flex-wrap: wrap; } .grow { flex: 1; }
    .lines { width: 100%; margin-bottom: 16px; } .lines input { width: 100%; }
    .num { text-align: end; } .ko { color: #b3261e; }
  `,
})
export class EntryForm {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = FIN_TABS;
  protected readonly fmt = amount;
  protected readonly journals = signal<{ code: string; label: string }[]>([]);
  protected readonly lines = signal<LineDraft[]>([this.blank(), this.blank()]);
  protected readonly saving = signal(false);
  private readonly version = signal(0);
  protected journal = 'OD';
  protected date = today();
  protected reference = '';
  protected description = '';

  protected readonly totals = computed(() => {
    this.version();
    return this.lines().reduce((t, l) => ({ debit: t.debit + (l.debit ?? 0), credit: t.credit + (l.credit ?? 0) }),
      { debit: 0, credit: 0 });
  });
  protected readonly balanced = computed(() => {
    const t = this.totals();
    return t.debit > 0 && Math.abs(t.debit - t.credit) < 0.005;
  });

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
      this.api.get<{ code: string; label: string }[]>('finance/journals', { companyId: c.id })
        .subscribe({ next: (j) => this.journals.set(j), error: (e) => this.notify.error(e) });
    }
  }

  private blank(): LineDraft {
    return { account: '', partner: '', description: '', debit: null, credit: null, costCenter: '' };
  }

  touch(): void {
    this.version.update((v) => v + 1);
  }

  add(): void {
    this.lines.update((l) => [...l, this.blank()]);
  }

  remove(i: number): void {
    this.lines.update((l) => l.filter((_, k) => k !== i));
  }

  private async partnerId(code: string): Promise<string | null> {
    if (!code) {
      return null;
    }
    const page = await firstValueFrom(this.api.get<Page<{ id: string; code: string }>>('masterdata/partners',
      { companyId: this.company.current()?.id, q: code, size: 20 }));
    return page.content.find((p) => p.code === code)?.id ?? null;
  }

  async save(): Promise<void> {
    const companyId = this.company.current()?.id;
    this.saving.set(true);
    try {
      const lines = [];
      for (const l of this.lines().filter((x) => x.account)) {
        lines.push({
          account: l.account.trim(), partnerId: await this.partnerId(l.partner.trim()), description: l.description || null,
          debit: l.debit ?? 0, credit: l.credit ?? 0, dueDate: null,
          analytics: l.costCenter ? { CC: l.costCenter.trim() } : null,
        });
      }
      const entry = await firstValueFrom(this.api.post<Entry>('finance/entries', {
        companyId, journal: this.journal, date: this.date, reference: this.reference || null,
        description: this.description, lines,
      }));
      this.notify.ok('fin.draftSaved');
      this.router.navigate(['/finance/entries', entry.id]);
    } catch (e) {
      this.notify.error(e);
    } finally {
      this.saving.set(false);
    }
  }
}
