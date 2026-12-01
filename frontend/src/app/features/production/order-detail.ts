import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { PRD_TABS, Row } from './production.routes';

/**
 * Production order: launch (PCI 2), consumption by lot and weight (PCI 3), declarations of outputs, scrap and downtime
 * (PCI 4 — outputs go to quarantine, PCI 5), completion and financial closing with yield and variance (PCI 6).
 */
@Component({
  selector: 'erp-production-order-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, SimpleTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="production" prefix="prd" [tabs]="tabs" />
    @if (order(); as o) {
      <erp-page-header [title]="o['number'] + ''" icon="precision_manufacturing"
        [subtitle]="o['item_code'] + ' — ' + o['item_name'] + ' · ' + o['bom_code'] + ' · ' + fmt(o['qty_planned'])
          + (o['subcontractor_name'] ? ' · ' + ('prd.subcontractor' | translate) + ' ' + o['subcontractor_name'] : '')">
        <erp-status data-testid="of-status" [status]="o['status']" [label]="'prd.status.' + o['status'] | translate" />
      </erp-page-header>
      <div class="kpis">
        <div class="erp-card k"><span>{{ 'prd.input' | translate }}</span><strong data-testid="of-input">{{ fmt(o['input_weight']) }} kg</strong></div>
        <div class="erp-card k"><span>{{ 'prd.output' | translate }}</span><strong data-testid="of-output">{{ fmt(o['output_weight']) }} kg</strong></div>
        <div class="erp-card k"><span>{{ 'prd.scrap' | translate }}</span><strong>{{ fmt(o['scrap_weight']) }} kg</strong></div>
        <div class="erp-card k"><span>{{ 'prd.yield' | translate }}</span>
          <strong data-testid="of-yield">{{ o['yield_pct'] ? fmt(o['yield_pct']) + ' %' : '—' }} / {{ fmt(o['standard_yield_pct']) }} %</strong></div>
        <div class="erp-card k"><span>{{ 'prd.variance' | translate }}</span><strong data-testid="of-variance">{{ money(o['variance']) }}</strong></div>
      </div>
      <h2>{{ 'prd.lines' | translate }}</h2>
      <erp-simple-table [columns]="lineColumns" [rows]="list('lines')" testId="of-lines" />
      <section class="erp-card actions">
        @if (o['status'] === 'CREATED') {
          <button mat-flat-button (click)="act('release')" data-testid="of-release"><mat-icon>play_arrow</mat-icon>{{ 'prd.release' | translate }}</button>
        }
        @if ((o['status'] === 'RELEASED' || o['status'] === 'IN_PROGRESS') && scales().length) {
          <div class="row" data-testid="of-scale">
            <strong>{{ 'prd.scale' | translate }}</strong>
            <select [ngModel]="scale" (ngModelChange)="pickScale($event)" data-testid="scale-select">
              <option value="">{{ 'prd.typedWeight' | translate }}</option>
              @for (b of scales(); track b['id']) { <option [value]="b['id']">{{ b['code'] }} — {{ b['name'] }}</option> }
            </select>
            @if (scale) {
              <select [(ngModel)]="reading" data-testid="scale-reading">
                <option value="">—</option>
                @for (r of readings(); track r['id']) { <option [value]="r['id']">{{ fmt(r['net_kg']) }} kg · {{ time(r['read_at']) }}</option> }
              </select>
              <button mat-button (click)="pickScale(scale)"><mat-icon>refresh</mat-icon></button>
            }
          </div>
        }
        @if (o['status'] === 'RELEASED' || o['status'] === 'IN_PROGRESS') {
          <div class="row" data-testid="of-consume-form">
            <strong>{{ 'prd.consume' | translate }}</strong>
            <select [(ngModel)]="cItem" data-testid="consume-item">
              @for (l of inputs(); track l['id']) { <option [value]="l['item_id']">{{ l['item_code'] }}</option> }
            </select>
            <input [(ngModel)]="cLot" [placeholder]="'pur.lot' | translate" data-testid="consume-lot" />
            <input [(ngModel)]="cLocation" [placeholder]="'inv.location' | translate" data-testid="consume-location" />
            <input type="number" [(ngModel)]="cQty" [placeholder]="'field.pieces' | translate" data-testid="consume-qty" />
            <input type="number" [(ngModel)]="cWeight" [placeholder]="'field.realWeight' | translate" data-testid="consume-weight" />
            <button mat-stroked-button (click)="consume()" data-testid="consume-run">{{ 'prd.consume' | translate }}</button>
          </div>
        }
        @if (o['status'] === 'IN_PROGRESS') {
          <div class="row" data-testid="of-declare-form">
            <strong>{{ 'prd.declare' | translate }}</strong>
            <select [(ngModel)]="dKind" data-testid="declare-kind">
              @for (k of kinds; track k) { <option [value]="k">{{ 'prd.kind.' + k | translate }}</option> }
            </select>
            @if (dKind === 'OUTPUT') {
              <select [(ngModel)]="dItem" data-testid="declare-item">
                @for (l of outputs(); track l['id']) { <option [value]="l['item_id']">{{ l['item_code'] }}</option> }
              </select>
              <input type="number" [(ngModel)]="dQty" [placeholder]="'field.pieces' | translate" data-testid="declare-qty" />
            }
            @if (dKind !== 'DOWNTIME') {
              <input type="number" [(ngModel)]="dWeight" [placeholder]="'field.realWeight' | translate" data-testid="declare-weight" />
            } @else {
              <input type="number" [(ngModel)]="dMinutes" [placeholder]="'prd.minutes' | translate" data-testid="declare-minutes" />
            }
            @if (dKind !== 'OUTPUT') {
              <input [(ngModel)]="dReason" [placeholder]="'inv.reason' | translate" data-testid="declare-reason" />
            }
            <button mat-stroked-button (click)="declare()" data-testid="declare-run">{{ 'prd.declare' | translate }}</button>
          </div>
          <button mat-flat-button (click)="act('complete')" data-testid="of-complete">{{ 'prd.complete' | translate }}</button>
        }
        @if (o['status'] === 'COMPLETED') {
          <button mat-flat-button (click)="act('close')" data-testid="of-close"><mat-icon>lock</mat-icon>{{ 'prd.close' | translate }}</button>
        }
      </section>
      <h2>{{ 'prd.consumptions' | translate }}</h2>
      <erp-simple-table [columns]="consumptionColumns" [rows]="list('consumptions')" testId="of-consumptions" />
      <h2>{{ 'prd.declarations' | translate }}</h2>
      <erp-simple-table [columns]="declarationColumns" [rows]="list('declarations')" testId="of-declarations" />
    }
  `,
  styles: `.kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 12px; margin-bottom: 12px; }
    .k { display: flex; flex-direction: column; gap: 4px; padding: 12px 14px; } .k span { color: var(--mat-sys-on-surface-variant); font-size: 13px; }
    .actions { display: flex; flex-direction: column; gap: 10px; padding: 12px 16px; margin: 12px 0; align-items: flex-start; }
    .row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
    .row input, .row select { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant);
      background: transparent; color: inherit; width: 130px; }`,
})
export class ProductionOrderDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = PRD_TABS;
  protected readonly fmt = qty;
  protected readonly money = amount;
  protected readonly kinds = ['OUTPUT', 'SCRAP', 'DOWNTIME'];
  protected readonly order = signal<Row | null>(null);
  protected cItem = '';
  protected cLot = '';
  protected cLocation = '';
  protected cQty: number | null = null;
  protected cWeight: number | null = null;
  protected dKind = 'OUTPUT';
  protected dItem = '';
  protected dQty: number | null = null;
  protected dWeight: number | null = null;
  protected dMinutes: number | null = null;
  protected dReason = '';
  protected readonly scales = signal<Row[]>([]);
  protected readonly readings = signal<Row[]>([]);
  protected scale = '';
  protected reading = '';
  protected readonly lineColumns: SimpleColumn<Row>[] = [
    { key: 'role', label: 'prd.role', value: (l) => l['role'] },
    { key: 'item', label: 'pur.item', value: (l) => l['item_code'] ?? '—' },
    { key: 'required', label: 'prd.required', value: (l) => qty(l['required_primary']) },
    { key: 'ratio', label: 'prd.ratio', value: (l) => (l['weight_ratio'] ? `${Number(l['weight_ratio']) * 100} %` : '') },
    { key: 'done', label: 'prd.done', value: (l) => qty(l['done_primary']) },
    { key: 'weight', label: 'field.realWeight', value: (l) => qty(l['done_secondary']) },
    { key: 'value', label: 'fin.amount', value: (l) => l['done_value'], numeric: true },
  ];
  protected readonly consumptionColumns: SimpleColumn<Row>[] = [
    { key: 'item', label: 'pur.item', value: (c) => c['item_code'] },
    { key: 'lot', label: 'pur.lot', value: (c) => c['lot_number'] },
    { key: 'qty', label: 'field.pieces', value: (c) => qty(c['qty_primary']) },
    { key: 'weight', label: 'field.realWeight', value: (c) => qty(c['qty_secondary']) },
    { key: 'value', label: 'fin.amount', value: (c) => c['value'], numeric: true },
    { key: 'by', label: 'inv.by', value: (c) => c['consumed_by'] },
  ];
  protected readonly declarationColumns: SimpleColumn<Row>[] = [
    { key: 'kind', label: 'prd.declare', value: (d) => d['kind'] },
    { key: 'item', label: 'pur.item', value: (d) => d['item_code'] ?? '' },
    { key: 'lot', label: 'pur.lot', value: (d) => d['lot_number'] ?? '' },
    { key: 'qty', label: 'field.pieces', value: (d) => qty(d['qty_primary']) },
    { key: 'weight', label: 'field.realWeight', value: (d) => qty(d['qty_secondary']) },
    { key: 'reason', label: 'inv.reason', value: (d) => d['reason'] ?? (d['minutes'] ? `${d['minutes']} min` : '') },
  ];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private loadScales(): void {
    const c = this.company.current()?.id;
    if (c) {
      this.api.get<Row[]>(`production/companies/${c}/scales`).subscribe({
        next: (s) => this.scales.set(s.filter((x) => x['active'])), error: () => this.scales.set([]) });
    }
  }

  pickScale(id: string): void {
    this.scale = id;
    this.reading = '';
    this.readings.set([]);
    if (id) {
      this.api.get<{ content: Row[] }>(`production/scales/${id}/readings`, { unusedOnly: true, size: 20 }).subscribe({
        next: (p) => this.readings.set(p.content), error: (e) => this.notify.error(e) });
    }
  }

  protected time(v: unknown): string {
    return v ? new Date(String(v)).toLocaleTimeString() : '';
  }

  private usedReading(): string | null {
    const r = this.reading || null;
    this.reading = '';
    return r;
  }

  private load(id: string): void {
    this.loadScales();
    this.api.get<Row>(`production/orders/${id}`).subscribe({ next: (o) => this.show(o), error: (e) => this.notify.error(e) });
  }

  private show(o: Row): void {
    this.order.set(o);
    if (this.scale) {
      this.pickScale(this.scale);
    }
    this.cItem ||= (this.inputs()[0]?.['item_id'] as string) ?? '';
    this.dItem ||= (this.outputs()[0]?.['item_id'] as string) ?? '';
  }

  protected list(key: string): Row[] {
    return (this.order()?.[key] as Row[]) ?? [];
  }

  protected inputs(): Row[] {
    return this.list('lines').filter((l) => l['role'] === 'INPUT');
  }

  protected outputs(): Row[] {
    return this.list('lines').filter((l) => l['role'] === 'OUTPUT' || l['role'] === 'BYPRODUCT');
  }

  act(action: string): void {
    this.api.post<Row>(`production/orders/${this.id()}/${action}`).subscribe({ next: (o) => this.show(o),
      error: (e) => this.notify.error(e) });
  }

  async consume(): Promise<void> {
    try {
      const loc = await firstValueFrom(this.api.get<Row>(`inventory/companies/${this.company.current()?.id}/locations/by-code`,
        { code: this.cLocation }));
      const o = await firstValueFrom(this.api.post<Row>(`production/orders/${this.id()}/consumptions`, { itemId: this.cItem,
        lotNumber: this.cLot, locationId: loc['id'], qtyPrimary: this.cQty, qtySecondary: this.cWeight,
        scaleReadingId: this.usedReading() }));
      this.show(o);
    } catch (e) {
      this.notify.error(e);
    }
  }

  declare(): void {
    this.api.post<Row>(`production/orders/${this.id()}/declarations`, { kind: this.dKind,
      itemId: this.dKind === 'OUTPUT' ? this.dItem : null, qtyPrimary: this.dKind === 'OUTPUT' ? this.dQty : null,
      qtySecondary: this.dWeight, minutes: this.dMinutes, reason: this.dReason || null,
      scaleReadingId: this.dKind === 'DOWNTIME' ? null : this.usedReading() }).subscribe({
      next: (o) => {
        this.show(o);
        this.dQty = null;
        this.dWeight = null;
        this.dReason = '';
      },
      error: (e) => this.notify.error(e),
    });
  }
}
