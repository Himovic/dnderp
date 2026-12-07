import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { qty } from '../inventory/inventory.routes';
import { Row } from './planning.routes';

/** Forecasts (sales), MRP run and its capacity load (PCI 0/1), validation by the planner, finite-capacity schedule. */
@Component({
  selector: 'erp-planning',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, SimpleTable, StatusChip, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule,
    MatInputModule, TranslatePipe],
  template: `
    <erp-page-header [title]="'pln.title' | translate" icon="calendar_month" [subtitle]="'pln.hint' | translate">
      <button mat-flat-button (click)="runMrp()" data-testid="mrp-run"><mat-icon>calculate</mat-icon>{{ 'pln.run' | translate }}</button>
      <button mat-stroked-button (click)="schedule(true)" data-testid="schedule-apply"><mat-icon>view_timeline</mat-icon>{{ 'pln.schedule' | translate }}</button>
    </erp-page-header>
    <h2>{{ 'pln.forecasts' | translate }}</h2>
    <section class="erp-card row">
      <mat-form-field appearance="outline"><mat-label>{{ 'pur.item' | translate }}</mat-label>
        <input matInput [(ngModel)]="fItem" data-testid="fc-item" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'pln.month' | translate }}</mat-label>
        <input matInput type="month" [(ngModel)]="fMonth" data-testid="fc-month" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'field.pieces' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="fQty" data-testid="fc-qty" /></mat-form-field>
      <button mat-stroked-button (click)="saveForecast()" data-testid="fc-save">{{ 'common.save' | translate }}</button>
    </section>
    <erp-simple-table [columns]="forecastColumns" [rows]="forecasts()" testId="forecasts" />
    @if (run(); as r) {
      <h2>{{ 'pln.runTitle' | translate }} {{ r['number'] }}
        <erp-status data-testid="mrp-status" [status]="r['status']" [label]="'pln.status.' + r['status'] | translate" /></h2>
      @if (r['stale_forecasts']) { <p class="warn">{{ 'pln.stale' | translate: { n: r['stale_forecasts'] } }}</p> }
      <erp-simple-table [columns]="orderColumns" [rows]="list(r, 'orders')" testId="mrp-orders" />
      <h3>{{ 'pln.capacity' | translate }}</h3>
      <erp-simple-table [columns]="capacityColumns" [rows]="list(r, 'capacity')" testId="mrp-capacity" />
      @if (r['status'] === 'PROPOSED') {
        <section class="erp-card row">
          <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'pln.override' | translate }}</mat-label>
            <input matInput [(ngModel)]="reason" data-testid="mrp-reason" /></mat-form-field>
          <button mat-flat-button (click)="validate()" data-testid="mrp-validate">{{ 'sal.validate' | translate }}</button>
        </section>
      }
    }
    @if (plan().length) {
      <h2>{{ 'pln.schedule' | translate }}</h2>
      <erp-simple-table [columns]="scheduleColumns" [rows]="plan()" testId="schedule" />
    }
  `,
  styles: `.row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 8px 0; }
    .grow { flex: 1; min-width: 260px; } .warn { color: var(--erp-warning); }`,
})
export class Planning {
  private readonly api = inject(ApiClient);
  private readonly lookup = inject(Lookup);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  private readonly company = inject(CompanyContext);
  protected readonly forecasts = signal<Row[]>([]);
  protected readonly run = signal<Row | null>(null);
  protected readonly plan = signal<Row[]>([]);
  protected fItem = '';
  protected fMonth = new Date().toISOString().substring(0, 7);
  protected fQty: number | null = null;
  protected reason = '';
  protected readonly forecastColumns: SimpleColumn<Row>[] = [
    { key: 'item', label: 'pur.item', value: (f) => `${f['item_code']} — ${f['item_name']}` },
    { key: 'period', label: 'pln.month', value: (f) => String(f['period']).substring(0, 7) },
    { key: 'qty', label: 'field.pieces', value: (f) => qty(f['qty']) },
    { key: 'by', label: 'inv.by', value: (f) => f['entered_by'] },
  ];
  protected readonly orderColumns: SimpleColumn<Row>[] = [
    { key: 'kind', label: 'pln.kind', value: (p) => this.translate.instant('pln.kinds.' + p['kind']) },
    { key: 'item', label: 'pur.item', value: (p) => p['item_code'] },
    { key: 'gross', label: 'pln.gross', value: (p) => qty(p['gross']) },
    { key: 'available', label: 'inv.free', value: (p) => qty(p['available']) },
    { key: 'scheduled', label: 'pln.scheduled', value: (p) => qty(p['scheduled']) },
    { key: 'net', label: 'pln.net', value: (p) => qty(p['qty']) },
    { key: 'load', label: 'pln.load', value: (p) => `${qty(p['load_hours'])} h` },
    { key: 'of', label: 'prd.order', value: (p) => (p['production_order_id'] ? '✓' : '') },
  ];
  protected readonly capacityColumns: SimpleColumn<Row>[] = [
    { key: 'wc', label: 'pln.workcenter', value: (c) => c['workcenter_code'] },
    { key: 'day', label: 'fin.date', value: (c) => c['day'] },
    { key: 'load', label: 'pln.load', value: (c) => `${qty(c['load_hours'])} h` },
    { key: 'cap', label: 'pln.capacityHours', value: (c) => `${qty(c['capacity_hours'])} h` },
    { key: 'over', label: 'pln.overloaded', value: (c) => (c['overloaded'] ? '⚠' : '') },
  ];
  protected readonly scheduleColumns: SimpleColumn<Row>[] = [
    { key: 'number', label: 'prd.order', value: (s) => s['number'] },
    { key: 'wc', label: 'pln.workcenter', value: (s) => s['workcenter_code'] },
    { key: 'hours', label: 'pln.load', value: (s) => `${qty(s['hours'])} h` },
    { key: 'start', label: 'prd.start', value: (s) => s['start'] },
    { key: 'end', label: 'pln.end', value: (s) => s['end'] },
  ];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => {
          this.loadForecasts();
          this.run.set(null);
          // the last run is shown unless the user started a new one meanwhile (slow initial load)
          this.api.get<Page<Row>>(`planning/companies/${c.id}/runs`, { size: 1 }).subscribe({
            next: (p) => p.content[0] && this.api.get<Row>(`planning/runs/${p.content[0]['id']}`)
              .subscribe((r) => this.run() === null && this.run.set(r)),
            error: () => undefined,
          });
        });
      }
    });
  }

  private loadForecasts(): void {
    this.api.get<Row[]>(`planning/companies/${this.company.current()?.id}/forecasts`).subscribe({
      next: (f) => this.forecasts.set(f), error: () => undefined });
  }

  protected list(r: Row, key: string): Row[] {
    return (r[key] as Row[]) ?? [];
  }

  async saveForecast(): Promise<void> {
    const itemId = await this.lookup.item(this.fItem);
    if (!itemId) {
      this.notify.error({ error: { detail: this.translate.instant('inv.unknownItem') } });
      return;
    }
    this.api.put<Row[]>(`planning/companies/${this.company.current()?.id}/forecasts`,
      [{ itemId, period: `${this.fMonth}-01`, qty: this.fQty }]).subscribe({
      next: (f) => this.forecasts.set(f), error: (e) => this.notify.error(e) });
  }

  runMrp(): void {
    this.api.post<Row>(`planning/companies/${this.company.current()?.id}/runs`, {}).subscribe({
      next: (r) => this.run.set(r), error: (e) => this.notify.error(e) });
  }

  validate(): void {
    this.api.post<Row>(`planning/runs/${this.run()?.['id']}/validate`, { reason: this.reason || null }).subscribe({
      next: (r) => this.run.set(r), error: (e) => this.notify.error(e) });
  }

  schedule(apply: boolean): void {
    const path = `planning/companies/${this.company.current()?.id}/schedule`;
    (apply ? this.api.post<Row[]>(path) : this.api.get<Row[]>(path)).subscribe({
      next: (s) => this.plan.set(s), error: (e) => this.notify.error(e) });
  }
}
