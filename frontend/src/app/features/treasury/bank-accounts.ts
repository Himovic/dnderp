import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { BankAccount, TRS_TABS } from './treasury.routes';

@Component({
  selector: 'erp-bank-accounts',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="treasury" prefix="trs" [tabs]="tabs" />
    <h1>{{ 'trs.accounts' | translate }}</h1>
    <erp-simple-table [columns]="columns" [rows]="accounts()" testId="bank-accounts" />
    <h2>{{ 'common.new' | translate }}</h2>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.code' | translate }}</mat-label><input matInput [(ngModel)]="code" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'trs.bank' | translate }}</mat-label><input matInput [(ngModel)]="bank" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>RIB</mat-label><input matInput [(ngModel)]="rib" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.account' | translate }}</mat-label><input matInput [(ngModel)]="gl" /></mat-form-field>
      <button mat-flat-button (click)="create()">{{ 'common.save' | translate }}</button>
    </div>
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }`,
})
export class BankAccounts {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = TRS_TABS;
  protected readonly accounts = signal<BankAccount[]>([]);
  protected code = '';
  protected bank = '';
  protected rib = '';
  protected gl = '512';
  protected readonly columns: SimpleColumn<BankAccount>[] = [
    { key: 'code', label: 'fin.code', value: (a) => a.code },
    { key: 'bank', label: 'trs.bank', value: (a) => a.bank_name },
    { key: 'rib', label: 'RIB', value: (a) => a.rib },
    { key: 'currency', label: 'fin.currency', value: (a) => a.currency },
    { key: 'gl', label: 'fin.account', value: (a) => a.gl_account },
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
      this.api.get<BankAccount[]>(`treasury/companies/${c.id}/bank-accounts`)
        .subscribe({ next: (a) => this.accounts.set(a), error: (e) => this.notify.error(e) });
    }
  }

  create(): void {
    this.api.post(`treasury/companies/${this.company.current()?.id}/bank-accounts`,
      { code: this.code, bankName: this.bank, rib: this.rib, currency: 'DZD', glAccount: this.gl })
      .subscribe({ next: () => { this.notify.ok('common.saved'); this.load(); }, error: (e) => this.notify.error(e) });
  }
}
