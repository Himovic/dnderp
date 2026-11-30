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
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Account, FIN_TABS, today } from './fin-api';

interface Scheme {
  eventType: string;
  journal: string;
  description: string;
}

/** Finance set-up: SCF initialisation, cost centres, exchange rates, posting schemes (parameters, no code). */
@Component({
  selector: 'erp-fin-setup',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="finance" prefix="fin" [tabs]="tabs" />
    <h1>{{ 'fin.setup' | translate }}</h1>
    <section>
      <h2>{{ 'fin.chart' | translate }}</h2>
      <p data-testid="accounts-count">{{ 'fin.accountsCount' | translate: { n: accounts().length } }}</p>
      @if (accounts().length === 0) {
        <mat-form-field appearance="outline"><mat-label>{{ 'fin.year' | translate }}</mat-label>
          <input matInput type="number" [(ngModel)]="year" data-testid="init-year" /></mat-form-field>
        <button mat-flat-button (click)="initialise()" data-testid="fin-initialise">{{ 'fin.initialise' | translate }}</button>
      }
    </section>
    <section>
      <h2>{{ 'fin.costCenters' | translate }}</h2>
      <p data-testid="cost-centers">{{ costCenters().join(', ') || '—' }}</p>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.code' | translate }}</mat-label>
        <input matInput [(ngModel)]="ccCode" data-testid="cc-code" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.label' | translate }}</mat-label>
        <input matInput [(ngModel)]="ccLabel" data-testid="cc-label" /></mat-form-field>
      <button mat-stroked-button (click)="addCostCenter()" data-testid="cc-add">{{ 'common.add' | translate }}</button>
    </section>
    <section>
      <h2>{{ 'fin.rates' | translate }}</h2>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.currency' | translate }}</mat-label>
        <mat-select [(ngModel)]="currency"><mat-option value="EUR">EUR</mat-option><mat-option value="USD">USD</mat-option></mat-select>
      </mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.rateType' | translate }}</mat-label>
        <mat-select [(ngModel)]="rateType">
          @for (t of ['SPOT', 'AVERAGE', 'CLOSING']; track t) { <mat-option [value]="t">{{ t }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.date' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="rateDate" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.rate' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="rate" /></mat-form-field>
      <button mat-stroked-button (click)="saveRate()">{{ 'common.save' | translate }}</button>
    </section>
    <section>
      <h2>{{ 'fin.schemes' | translate }}</h2>
      <erp-simple-table [columns]="schemeColumns" [rows]="schemes()" testId="schemes" />
    </section>
  `,
  styles: `section { margin-bottom: 24px; } mat-form-field { margin-inline-end: 8px; }`,
})
export class Setup {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = FIN_TABS;
  protected readonly accounts = signal<Account[]>([]);
  protected readonly costCenters = signal<string[]>([]);
  protected readonly schemes = signal<Scheme[]>([]);
  protected year = new Date().getFullYear();
  protected ccCode = '';
  protected ccLabel = '';
  protected currency = 'EUR';
  protected rateType = 'SPOT';
  protected rateDate = today();
  protected rate: number | null = null;
  protected readonly schemeColumns: SimpleColumn<Scheme>[] = [
    { key: 'eventType', label: 'fin.event', value: (s) => s.eventType },
    { key: 'journal', label: 'fin.journal', value: (s) => s.journal },
    { key: 'description', label: 'fin.description', value: (s) => s.description },
  ];

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    const companyId = this.company.current()?.id;
    if (!companyId) {
      return;
    }
    this.api.get<Account[]>('finance/accounts', { companyId }).subscribe({ next: (a) => this.accounts.set(a), error: () => undefined });
    this.api.get<{ code: string }[]>('finance/analytic/values', { companyId, axis: 'CC' })
      .subscribe({ next: (v) => this.costCenters.set(v.map((x) => x.code)), error: () => undefined });
    this.api.get<Scheme[]>('finance/posting-schemes').subscribe({ next: (s) => this.schemes.set(s), error: () => undefined });
  }

  initialise(): void {
    this.api.post('finance/setup/initialise', { companyId: this.company.current()?.id, year: this.year }).subscribe({
      next: () => { this.notify.ok('fin.initialised'); this.load(); },
      error: (e) => this.notify.error(e),
    });
  }

  addCostCenter(): void {
    this.api.post('finance/analytic/values', {
      companyId: this.company.current()?.id, axis: 'CC', code: this.ccCode, label: this.ccLabel || this.ccCode,
    }).subscribe({
      next: () => { this.notify.ok('common.saved'); this.ccCode = ''; this.ccLabel = ''; this.load(); },
      error: (e) => this.notify.error(e),
    });
  }

  saveRate(): void {
    this.api.put('finance/exchange-rates', { currency: this.currency, date: this.rateDate, type: this.rateType, rate: this.rate })
      .subscribe({ next: () => this.notify.ok('common.saved'), error: (e) => this.notify.error(e) });
  }
}
