import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row } from './quality.routes';

/** Control plans (validated by another user) and measuring instruments (calibration). */
@Component({
  selector: 'erp-plans',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    <erp-page-header [title]="'qua.plans' | translate" icon="checklist" [subtitle]="'qua.plansHint' | translate" />
    <section class="erp-card row">
      <input [(ngModel)]="code" [placeholder]="'field.code' | translate" data-testid="plan-code" />
      <input class="grow" [(ngModel)]="name" [placeholder]="'field.name' | translate" data-testid="plan-name" />
      <input [(ngModel)]="item" [placeholder]="'pur.item' | translate" data-testid="plan-item" />
      <select [(ngModel)]="trigger" data-testid="plan-trigger">
        @for (t of triggers; track t) { <option [value]="t">{{ 'qua.trigger.' + t | translate }}</option> }
      </select>
      <input type="number" [(ngModel)]="sample" [placeholder]="'qua.sample' | translate" />
      <textarea class="grow" [(ngModel)]="chars" [placeholder]="'qua.charsHint' | translate" data-testid="plan-chars"></textarea>
      <button mat-flat-button (click)="create()" data-testid="plan-create"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
    <table class="lines" data-testid="plans">
      <tr><th>{{ 'field.code' | translate }}</th><th>{{ 'field.name' | translate }}</th><th>{{ 'pur.item' | translate }}</th>
        <th>{{ 'qua.triggerLabel' | translate }}</th><th>{{ 'field.status' | translate }}</th><th></th></tr>
      @for (p of plans(); track p['id']) {
        <tr data-testid="plan-row"><td>{{ p['code'] }} v{{ p['version'] }}</td><td>{{ p['name'] }}</td><td>{{ p['item_code'] ?? '*' }}</td>
          <td>{{ 'qua.trigger.' + p['trigger_kind'] | translate }}</td>
          <td><erp-status [status]="p['status']" [label]="'qua.status.' + p['status'] | translate" /></td>
          <td>@if (p['status'] === 'DRAFT') { <button mat-stroked-button (click)="validate(p)">{{ 'qua.validate' | translate }}</button> }</td></tr>
      }
    </table>
    <h2>{{ 'qua.instruments' | translate }}</h2>
    <section class="erp-card row">
      <input [(ngModel)]="iCode" [placeholder]="'field.code' | translate" />
      <input class="grow" [(ngModel)]="iName" [placeholder]="'field.name' | translate" />
      <input type="date" [(ngModel)]="iDate" />
      <button mat-stroked-button (click)="addInstrument()"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
    <table class="lines" data-testid="instruments">
      <tr><th>{{ 'field.code' | translate }}</th><th>{{ 'field.name' | translate }}</th><th>{{ 'qua.calibrationDue' | translate }}</th><th></th></tr>
      @for (s of instruments(); track s['id']) {
        <tr [class.ko]="overdue(s)"><td>{{ s['code'] }}</td><td>{{ s['name'] }}</td><td>{{ s['calibration_due'] ?? '—' }}</td>
          <td><button mat-button (click)="calibrate(s)">{{ 'qua.calibrated' | translate }}</button></td></tr>
      }
    </table>
  `,
  styles: QUA_STYLES,
})
export class Plans {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly lookup = inject(Lookup);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly triggers = ['RECEIPT', 'PRODUCTION', 'STORAGE', 'ANY'];
  protected readonly plans = signal<Row[]>([]);
  protected readonly instruments = signal<Row[]>([]);
  protected code = '';
  protected name = '';
  protected item = '';
  protected trigger = 'RECEIPT';
  protected sample = 1;
  protected chars = '';
  protected iCode = '';
  protected iName = '';
  protected iDate = new Date().toISOString().slice(0, 10);

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    const c = this.company.current()?.id;
    this.api.get<Row[]>(`quality/companies/${c}/plans`).subscribe({ next: (p) => this.plans.set(p), error: (e) => this.notify.error(e) });
    this.api.get<Row[]>(`quality/companies/${c}/instruments`).subscribe({ next: (p) => this.instruments.set(p), error: () => undefined });
  }

  protected overdue(s: Row): boolean {
    return !s['calibration_due'] || String(s['calibration_due']) < new Date().toISOString().slice(0, 10);
  }

  async create(): Promise<void> {
    // one characteristic per line: name ; MEASURE|ATTRIBUTE ; unit ; min ; max ; instrument (o/n) ; reagent (o/n)
    const characteristics = this.chars.split('\n').map((l) => l.trim()).filter((l) => l).map((l) => {
      const [name, kind, unit, min, max, instrument, reagent] = l.split(';').map((x) => x?.trim());
      return { name, kind: kind || 'MEASURE', unit: unit || null, min: min ? Number(min) : null, max: max ? Number(max) : null,
        method: null, instrumentRequired: instrument === 'o' || instrument === 'y', reagentRequired: reagent === 'o' || reagent === 'y',
        critical: true };
    });
    const itemId = this.item ? await this.lookup.item(this.item) : null;
    this.api.post(`quality/companies/${this.company.current()?.id}/plans`, { code: this.code, name: this.name, itemId,
      trigger: this.trigger, sampleSize: this.sample, characteristics }).subscribe({ next: () => this.load(),
      error: (e) => this.notify.error(e) });
  }

  validate(p: Row): void {
    this.api.post(`quality/plans/${p['id']}/validate`).subscribe({ next: () => this.load(), error: (e) => this.notify.error(e) });
  }

  addInstrument(): void {
    this.api.post(`quality/companies/${this.company.current()?.id}/instruments`, { code: this.iCode, name: this.iName,
      calibratedOn: this.iDate, calibrationDays: null }).subscribe({ next: () => this.load(), error: (e) => this.notify.error(e) });
  }

  calibrate(s: Row): void {
    this.api.post(`quality/instruments/${s['id']}/calibration?on=${new Date().toISOString().slice(0, 10)}`).subscribe({
      next: () => this.load(), error: (e) => this.notify.error(e) });
  }
}
