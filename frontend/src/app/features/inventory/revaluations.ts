import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { INV_TABS, Row } from './inventory.routes';

/**
 * Average cost under control (EXT-0169..0171): justified revaluations validated by another user, and dated
 * valuations reconciled with the stock accounts, validated only when reconciled.
 */
@Component({
  selector: 'erp-revaluations',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    <erp-page-header [title]="'inv.revaluations' | translate" icon="price_change"
      [subtitle]="'inv.revaluationsHint' | translate">
      <button mat-flat-button (click)="runValuation()" data-testid="valuation-run">{{ 'inv.runValuation' | translate }}</button>
    </erp-page-header>

    <section class="erp-card form">
      <mat-form-field appearance="outline"><mat-label>{{ 'pur.item' | translate }}</mat-label>
        <input matInput [(ngModel)]="itemCode" data-testid="reval-item" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'inv.newUnitCost' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="newCost" data-testid="reval-cost" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'inv.costCenter' | translate }}</mat-label>
        <input matInput [(ngModel)]="costCenter" data-testid="reval-cc" /></mat-form-field>
      <mat-form-field appearance="outline" class="wide"><mat-label>{{ 'inv.reason' | translate }}</mat-label>
        <input matInput [(ngModel)]="reason" data-testid="reval-reason" /></mat-form-field>
      <button mat-stroked-button (click)="request()" data-testid="reval-request">{{ 'inv.requestRevaluation' | translate }}</button>
    </section>

    @if (selected(); as s) {
      <section class="erp-card decision" data-testid="reval-selected">
        <strong>{{ s['number'] }}</strong>
        <span>{{ fmt(s['old_unit_cost']) }} → {{ fmt(s['new_unit_cost']) }} · Δ {{ fmt(s['delta_value']) }} DA
          · {{ s['variance_pct'] }} %</span>
        @if (s['status'] === 'PENDING') {
          <button mat-flat-button (click)="decide('approve')" data-testid="reval-approve">{{ 'inv.approve' | translate }}</button>
          <button mat-stroked-button (click)="decide('reject')" data-testid="reval-reject">{{ 'inv.reject' | translate }}</button>
        }
      </section>
    }
    @if (key()) {
      <erp-data-table [columns]="revColumns" [fetch]="revFetch" [reloadKey]="key() + '-' + version()"
        (rowClick)="selected.set($event)" testId="revaluations-table" />
    }

    <h3>{{ 'inv.valuations' | translate }}</h3>
    @if (run(); as r) {
      <section class="erp-card decision" data-testid="valuation-selected">
        <strong>{{ r['number'] }}</strong>
        <span>{{ fmt(r['stock_value']) }} / {{ fmt(r['ledger_value']) }} · Δ {{ fmt(r['difference']) }}</span>
        @if (r['status'] !== 'VALIDATED') {
          <button mat-flat-button (click)="validate()" data-testid="valuation-validate">{{ 'inv.validateValuation' | translate }}</button>
        }
      </section>
    }
    @if (key()) {
      <erp-data-table [columns]="runColumns" [fetch]="runFetch" [reloadKey]="key() + '-' + version()"
        (rowClick)="run.set($event)" testId="valuations-table" />
    }
  `,
  styles: `.form, .decision { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; padding: 12px 16px;
      margin-bottom: 16px; } .wide { flex: 1 1 280px; } h3 { margin: 24px 0 8px; }`,
})
export class Revaluations {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly lookup = inject(Lookup);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = INV_TABS;
  protected readonly fmt = amount;
  protected readonly version = signal(0);
  protected readonly key = computed(() => this.company.current()?.id);
  protected readonly selected = signal<Row | null>(null);
  protected readonly run = signal<Row | null>(null);
  protected itemCode = '';
  protected newCost: number | null = null;
  protected costCenter = '';
  protected reason = '';

  protected readonly revColumns: Column<Row>[] = [
    { key: 'number', label: 'field.number', value: (r) => r['number'] as string },
    { key: 'old', label: 'inv.unitCost', value: (r) => amount(r['old_unit_cost']) },
    { key: 'new', label: 'inv.newUnitCost', value: (r) => amount(r['new_unit_cost']) },
    { key: 'delta', label: 'inv.adjustmentValue', value: (r) => amount(r['delta_value']) },
    { key: 'variance', label: 'inv.variance', value: (r) => `${r['variance_pct']} %` },
    { key: 'by', label: 'inv.requested', value: (r) => r['requested_by'] as string },
    { key: 'status', label: 'field.status', value: (r) => r['status'] as string, status: (r) => r['status'] as string },
  ];
  protected readonly runColumns: Column<Row>[] = [
    { key: 'number', label: 'field.number', value: (r) => r['number'] as string },
    { key: 'asOf', label: 'field.date', value: (r) => r['as_of'] as string },
    { key: 'stock', label: 'inv.valuation', value: (r) => amount(r['stock_value']) },
    { key: 'ledger', label: 'inv.ledger', value: (r) => amount(r['ledger_value']) },
    { key: 'diff', label: 'inv.difference', value: (r) => amount(r['difference']) },
    { key: 'reconciled', label: 'inv.reconciled', value: (r) => (r['reconciled'] ? '✓' : '✗') },
    { key: 'status', label: 'field.status', value: (r) => r['status'] as string, status: (r) => r['status'] as string },
  ];
  protected readonly revFetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`inventory/companies/${this.key()}/revaluations`, { page: r.page, size: r.size });
  protected readonly runFetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`inventory/companies/${this.key()}/valuations`, { page: r.page, size: r.size });

  async request(): Promise<void> {
    const itemId = await this.lookup.item(this.itemCode);
    if (!itemId) {
      this.notify.error({ error: { detail: this.translate.instant('inv.unknownItem') } });
      return;
    }
    this.api.post<Row>(`inventory/companies/${this.key()}/revaluations`, { itemId, newUnitCost: this.newCost,
      reason: this.reason, costCenter: this.costCenter || null }).subscribe({
      next: (r) => { this.selected.set(r); this.reason = ''; this.version.update((v) => v + 1); },
      error: (e) => this.notify.error(e),
    });
  }

  decide(action: 'approve' | 'reject'): void {
    const s = this.selected();
    if (!s) {
      return;
    }
    this.api.post<Row>(`inventory/revaluations/${s['id']}/${action}`, { comment: this.reason || null }).subscribe({
      next: (r) => { this.selected.set(r); this.version.update((v) => v + 1); },
      error: (e) => this.notify.error(e),
    });
  }

  runValuation(): void {
    this.api.post<Row>(`inventory/companies/${this.key()}/valuations`, {}).subscribe({
      next: (r) => { this.run.set(r); this.version.update((v) => v + 1); },
      error: (e) => this.notify.error(e),
    });
  }

  validate(): void {
    const r = this.run();
    if (!r) {
      return;
    }
    this.api.post<Row>(`inventory/valuations/${r['id']}/validate`, {}).subscribe({
      next: (v) => { this.run.set(v); this.version.update((x) => x + 1); },
      error: (e) => this.notify.error(e),
    });
  }
}
