import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { PRD_TABS, Row } from './production.routes';

/** Connected scales: declaration, calibration by quality (overdue scales refuse readings), readings at the scale. */
@Component({
  selector: 'erp-scales',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="production" prefix="prd" [tabs]="tabs" />
    <erp-page-header [title]="'prd.scales' | translate" icon="scale" [subtitle]="'prd.scalesHint' | translate" />
    <section class="erp-card row">
      <input [(ngModel)]="code" [placeholder]="'field.code' | translate" data-testid="scale-code" />
      <input [(ngModel)]="name" [placeholder]="'field.name' | translate" data-testid="scale-name" />
      <input type="number" [(ngModel)]="capacity" [placeholder]="'prd.capacity' | translate" data-testid="scale-capacity" />
      <input type="date" [(ngModel)]="calibratedOn" data-testid="scale-calibrated" />
      <button mat-flat-button (click)="add()" data-testid="scale-add"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
    <table class="lines" data-testid="scales">
      <tr><th>{{ 'field.code' | translate }}</th><th>{{ 'field.name' | translate }}</th><th>{{ 'prd.capacity' | translate }}</th>
        <th>{{ 'prd.calibrationDue' | translate }}</th><th></th><th>{{ 'prd.reading' | translate }}</th></tr>
      @for (s of scales(); track s['id']; let i = $index) {
        <tr data-testid="scale-row" [class.overdue]="overdue(s)">
          <td>{{ s['code'] }}</td><td>{{ s['name'] }}</td><td class="num">{{ fmt(s['capacity_kg']) }} kg</td>
          <td>{{ s['calibration_due'] ?? '—' }}</td>
          <td><button mat-button (click)="calibrate(s)" [attr.data-testid]="'scale-calibrate-' + i">{{ 'prd.calibrate' | translate }}</button></td>
          <td class="reading">
            <input type="number" [(ngModel)]="gross[i]" [placeholder]="'prd.gross' | translate" [attr.data-testid]="'scale-gross-' + i" />
            <input type="number" [(ngModel)]="tare[i]" [placeholder]="'prd.tare' | translate" [attr.data-testid]="'scale-tare-' + i" />
            <button mat-stroked-button (click)="read(s, i)" [attr.data-testid]="'scale-read-' + i"><mat-icon>scale</mat-icon></button>
          </td>
        </tr>
      }
    </table>
  `,
  styles: `.row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin-bottom: 16px; }
    input { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant); background: transparent;
      color: inherit; width: 140px; }
    .lines { width: 100%; border-collapse: collapse; } .lines th, .lines td { padding: 6px 8px; text-align: start;
      border-bottom: 1px solid var(--mat-sys-outline-variant); }
    .num { text-align: end; } .reading { display: flex; gap: 6px; align-items: center; } .reading input { width: 100px; }
    tr.overdue td { color: var(--mat-sys-error); }`,
})
export class Scales {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = PRD_TABS;
  protected readonly fmt = qty;
  protected readonly scales = signal<Row[]>([]);
  protected code = '';
  protected name = '';
  protected capacity: number | null = null;
  protected calibratedOn = new Date().toISOString().slice(0, 10);
  protected gross: (number | null)[] = [];
  protected tare: (number | null)[] = [];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    this.api.get<Row[]>(`production/companies/${this.company.current()?.id}/scales`).subscribe({
      next: (s) => this.scales.set(s), error: (e) => this.notify.error(e) });
  }

  protected overdue(s: Row): boolean {
    return !s['calibration_due'] || String(s['calibration_due']) < new Date().toISOString().slice(0, 10);
  }

  add(): void {
    this.api.post(`production/companies/${this.company.current()?.id}/scales`, { code: this.code, name: this.name,
      capacityKg: this.capacity, calibratedOn: this.calibratedOn || null, calibrationDays: null }).subscribe({
      next: () => {
        this.code = '';
        this.name = '';
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }

  calibrate(s: Row): void {
    this.api.post(`production/scales/${s['id']}/calibration?on=${new Date().toISOString().slice(0, 10)}`).subscribe({
      next: () => this.load(), error: (e) => this.notify.error(e) });
  }

  read(s: Row, i: number): void {
    this.api.post(`production/scales/${s['id']}/readings`, { grossKg: this.gross[i], tareKg: this.tare[i] ?? 0,
      stable: true }).subscribe({
      next: () => {
        this.gross[i] = null;
        this.tare[i] = null;
        this.notify.ok('prd.readingRecorded');
      },
      error: (e) => this.notify.error(e),
    });
  }
}
