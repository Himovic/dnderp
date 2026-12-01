import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable, amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { INV_TABS, Row, qty } from './inventory.routes';

/**
 * Lot traceability (D03): origin, every movement with its source document, current stock and downstream
 * documents; quality actions (block, two-person release, non-conformity, scrap).
 */
@Component({
  selector: 'erp-lot-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule,
    MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    @if (lot(); as l) {
      <erp-page-header [title]="'inv.lot' | translate: { n: l['lot_number'] }" icon="qr_code_2"
        [subtitle]="l['item_code'] + ' — ' + l['item_name']">
        <erp-status data-testid="lot-status" [status]="l['status']" [label]="'inv.lotStatus.' + l['status'] | translate" />
      </erp-page-header>
      <div class="cards">
        <div class="erp-card"><span class="k">{{ 'inv.origin' | translate }}</span>
          <strong data-testid="lot-origin">{{ l['origin_type'] }} · {{ l['origin_ref'] }}</strong></div>
        <div class="erp-card"><span class="k">{{ 'inv.expiry' | translate }}</span><strong data-testid="lot-expiry">{{ l['expiry_date'] ?? '—' }}</strong></div>
        <div class="erp-card"><span class="k">{{ 'inv.statusReason' | translate }}</span><strong>{{ l['status_reason'] ?? '—' }}</strong></div>
        @if (l['release_first_by']) {
          <div class="erp-card warn"><span class="k">{{ 'inv.releasePending' | translate }}</span>
            <strong data-testid="release-pending">{{ l['release_first_by'] }}</strong></div>
        }
      </div>
      <section class="erp-card actions">
        <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'inv.reason' | translate }}</mat-label>
          <input matInput [(ngModel)]="reason" data-testid="lot-reason" /></mat-form-field>
        <button mat-stroked-button (click)="act('block')" data-testid="lot-block"><mat-icon>block</mat-icon>{{ 'inv.block' | translate }}</button>
        <button mat-flat-button (click)="act('release')" data-testid="lot-release"><mat-icon>verified</mat-icon>{{ 'inv.release' | translate }}</button>
        <button mat-stroked-button (click)="act('non-conforming')" data-testid="lot-nc"><mat-icon>report</mat-icon>{{ 'inv.nonConforming' | translate }}</button>
      </section>
      <h2>{{ 'inv.stockOfLot' | translate }}</h2>
      <erp-simple-table [columns]="stockColumns" [rows]="list('stock')" testId="lot-stock" />
      <h2>{{ 'inv.movements' | translate }}</h2>
      <erp-simple-table [columns]="movementColumns" [rows]="list('movements')" testId="lot-movements" />
      <h2>{{ 'inv.downstream' | translate }}</h2>
      <erp-simple-table [columns]="downstreamColumns" [rows]="list('downstream')" testId="lot-downstream" />
    }
  `,
  styles: `.cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 12px; margin-bottom: 16px; }
    .cards .erp-card { display: flex; flex-direction: column; gap: 4px; padding: 14px 16px; }
    .k { color: var(--mat-sys-on-surface-variant); font-size: 13px; }
    .warn { border-inline-start: 4px solid var(--erp-warning); }
    .actions { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; padding: 12px 16px; margin-bottom: 16px; }
    .grow { flex: 1; min-width: 260px; }`,
})
export class LotDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = INV_TABS;
  protected readonly lot = signal<Row | null>(null);
  protected reason = '';
  protected readonly stockColumns: SimpleColumn<Row>[] = [
    { key: 'location', label: 'inv.location', value: (r) => r['location_code'] },
    { key: 'qty', label: 'field.pieces', value: (r) => qty(r['qty_primary']) },
    { key: 'weight', label: 'field.realWeight', value: (r) => qty(r['qty_secondary']) },
    { key: 'reserved', label: 'inv.reserved', value: (r) => qty(r['reserved_primary']) },
  ];
  protected readonly movementColumns: SimpleColumn<Row>[] = [
    { key: 'date', label: 'fin.date', value: (r) => String(r['created_at'] ?? '').substring(0, 16).replace('T', ' ') },
    { key: 'type', label: 'inv.movementType', value: (r) => r['movement_type'] },
    { key: 'from', label: 'inv.from', value: (r) => r['from_location_code'] ?? '' },
    { key: 'to', label: 'inv.to', value: (r) => r['to_location_code'] ?? '' },
    { key: 'qty', label: 'field.pieces', value: (r) => qty(r['qty_primary']) },
    { key: 'weight', label: 'field.realWeight', value: (r) => qty(r['qty_secondary']) },
    { key: 'value', label: 'fin.amount', value: (r) => amount(r['value']), numeric: true },
    { key: 'source', label: 'inv.source', value: (r) => `${r['source_type'] ?? ''} ${r['source_id'] ?? ''}` },
    { key: 'by', label: 'inv.by', value: (r) => r['created_by'] },
  ];
  protected readonly downstreamColumns: SimpleColumn<Row>[] = [
    { key: 'type', label: 'inv.source', value: (r) => r['source_type'] },
    { key: 'id', label: 'fin.reference', value: (r) => r['source_id'] },
    { key: 'qty', label: 'field.pieces', value: (r) => qty(r['qty_primary']) },
    { key: 'weight', label: 'field.realWeight', value: (r) => qty(r['qty_secondary']) },
  ];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  protected list(key: string): Row[] {
    return (this.lot()?.[key] as Row[]) ?? [];
  }

  private load(id: string): void {
    this.api.get<Row>(`inventory/lots/${id}`).subscribe({ next: (l) => this.lot.set(l), error: (e) => this.notify.error(e) });
  }

  act(action: 'block' | 'release' | 'non-conforming'): void {
    const body = action === 'release' ? { comment: this.reason } : { reason: this.reason };
    this.api.post<Row>(`inventory/lots/${this.id()}/${action}`, body).subscribe({
      next: (l) => {
        this.lot.set(l);
        this.notify.ok('common.saved');
      },
      error: (e) => this.notify.error(e),
    });
  }
}
