import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { Row, WMS_TABS } from './warehouse.routes';

interface Scan {
  location: string;
  lot: string;
  qty: number | null;
  weight: number | null;
}

/**
 * Pick list: picking by scan (location, lot or SSCC, quantity, real weight — SCE-019), blind final control by another
 * user (SCE-020), shipment posting the cost of the goods.
 */
@Component({
  selector: 'erp-pick-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="warehouse" prefix="wms" [tabs]="tabs" />
    @if (list(); as p) {
      <erp-page-header [title]="p['number'] + ''" icon="shopping_basket" [subtitle]="(p['customer_ref'] ?? '') + ' · ' + (p['dock_code'] ?? '')">
        <erp-status data-testid="pl-status" [status]="p['status']" [label]="'wms.plStatus.' + p['status'] | translate" />
      </erp-page-header>
      <table class="lines" data-testid="pl-lines">
        <tr><th>{{ 'inv.location' | translate }}</th><th>{{ 'pur.item' | translate }}</th><th>{{ 'pur.lot' | translate }}</th>
          <th>{{ 'inv.reserved' | translate }}</th><th>{{ 'wms.picked' | translate }}</th>
          <th>{{ 'wms.scanLocation' | translate }}</th><th>{{ 'wms.scanLot' | translate }}</th>
          <th>{{ 'field.pieces' | translate }}</th><th>{{ 'field.realWeight' | translate }}</th><th></th></tr>
        @for (l of lines(); track l['id']; let i = $index) {
          <tr data-testid="pl-line">
            <td>{{ l['location_code'] }}</td><td>{{ l['item_code'] }}</td><td data-testid="pl-lot">{{ l['lot_number'] }}</td>
            <td class="num">{{ fmt(l['reserved_primary']) }}</td>
            <td class="num" [attr.data-testid]="'pl-picked-' + i">{{ l['picked_primary'] !== undefined ? fmt(l['picked_primary']) : '•••' }}</td>
            <td><input [(ngModel)]="scans[i].location" [attr.data-testid]="'scan-location-' + i" /></td>
            <td><input [(ngModel)]="scans[i].lot" [attr.data-testid]="'scan-lot-' + i" /></td>
            <td><input type="number" [(ngModel)]="scans[i].qty" [attr.data-testid]="'scan-qty-' + i" /></td>
            <td><input type="number" [(ngModel)]="scans[i].weight" [attr.data-testid]="'scan-weight-' + i" /></td>
            <td>@if (p['status'] === 'OPEN' || p['status'] === 'PICKED') {
              <button mat-button (click)="pick(i)" [attr.data-testid]="'pick-' + i">{{ 'wms.pick' | translate }}</button> }</td>
          </tr>
        }
      </table>
      <div class="actions">
        @if (p['status'] === 'PICKED') {
          <button mat-flat-button (click)="control()" data-testid="pl-control">{{ 'wms.control' | translate }}</button>
        }
        @if (p['status'] === 'CONTROLLED') {
          <mat-form-field appearance="outline"><mat-label>{{ 'fin.costCenter' | translate }}</mat-label>
            <input matInput [(ngModel)]="costCenter" data-testid="pl-cc" /></mat-form-field>
          <button mat-flat-button (click)="ship()" data-testid="pl-ship">{{ 'wms.ship' | translate }}</button>
        }
        @if (p['status'] === 'SHIPPED') {
          <span data-testid="pl-value">{{ 'wms.shippedValue' | translate }} : {{ money(p['shipped_value']) }} DA</span>
        }
      </div>
    }
  `,
  styles: `.lines { width: 100%; } .lines td, .lines th { padding: 6px 8px; } .lines input { width: 110px; }
    .num { text-align: end; } .actions { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; margin: 16px 0; }`,
})
export class PickDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = WMS_TABS;
  protected readonly fmt = qty;
  protected readonly money = amount;
  protected readonly list = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected scans: Scan[] = [];
  protected costCenter = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`warehouse/pick-lists/${id}`).subscribe({ next: (p) => this.show(p),
        error: (e) => this.notify.error(e) }));
    });
  }

  private show(p: Row): void {
    const lines = (p['lines'] as Row[]) ?? [];
    this.scans = lines.map(() => ({ location: '', lot: '', qty: null, weight: null }));
    this.list.set(p);
    this.lines.set(lines);
  }

  pick(i: number): void {
    const l = this.lines()[i];
    const s = this.scans[i];
    this.api.post<Row>(`warehouse/pick-lines/${l['id']}/pick`, { locationCode: s.location, lotOrSscc: s.lot,
      qtyPrimary: s.qty, qtySecondary: s.weight, clientRef: crypto.randomUUID() })
      .subscribe({ next: (p) => this.show(p), error: (e) => this.notify.error(e) });
  }

  control(): void {
    const entries = this.lines().map((l, i) => ({ lineId: l['id'], lotOrSscc: this.scans[i].lot || null,
      qtyPrimary: this.scans[i].qty, qtySecondary: this.scans[i].weight }));
    this.api.post<Row>(`warehouse/pick-lists/${this.id()}/control`, { entries })
      .subscribe({ next: (p) => this.show(p), error: (e) => this.notify.error(e) });
  }

  ship(): void {
    this.api.post<Row>(`warehouse/pick-lists/${this.id()}/ship`, { costCenter: this.costCenter || null })
      .subscribe({ next: (p) => this.show(p), error: (e) => this.notify.error(e) });
  }
}
