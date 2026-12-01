import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { INV_TABS, Row, qty } from './inventory.routes';

interface Received {
  qty: number | null;
  weight: number | null;
}

/** Transfer: FEFO shipment from the origin warehouse, receipt at destination (shortage = transit loss with reason). */
@Component({
  selector: 'erp-transfer-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    @if (transfer(); as t) {
      <erp-page-header [title]="t['number'] + ''" icon="swap_horiz"
        [subtitle]="t['from_warehouse_code'] + ' → ' + t['to_location_code']">
        <erp-status data-testid="tr-status" [status]="t['status']" [label]="'inv.trStatus.' + t['status'] | translate" />
      </erp-page-header>
      <table class="lines" data-testid="tr-lines">
        <tr><th>{{ 'pur.item' | translate }}</th><th>{{ 'pur.lot' | translate }}</th><th>{{ 'inv.requested' | translate }}</th>
          <th>{{ 'inv.shipped' | translate }}</th><th>{{ 'inv.shippedWeight' | translate }}</th>
          <th>{{ 'inv.received' | translate }}</th><th>{{ 'field.realWeight' | translate }}</th></tr>
        @for (l of lines(); track l['id']; let i = $index) {
          <tr data-testid="tr-line"><td>{{ l['item_code'] }}</td><td>{{ l['lot_number'] ?? '—' }}</td>
            <td class="num">{{ fmt(l['qty_primary']) }}</td><td class="num">{{ fmt(l['shipped_primary']) }}</td>
            <td class="num">{{ fmt(l['shipped_secondary']) }}</td>
            @if (t['status'] === 'IN_TRANSIT') {
              <td><input type="number" [(ngModel)]="received[i].qty" [attr.data-testid]="'tr-rec-qty-' + i" /></td>
              <td><input type="number" [(ngModel)]="received[i].weight" [attr.data-testid]="'tr-rec-weight-' + i" /></td>
            } @else {
              <td class="num">{{ fmt(l['received_primary']) }}</td><td class="num">{{ fmt(l['received_secondary']) }}</td>
            }
          </tr>
        }
      </table>
      <div class="actions">
        @if (t['status'] === 'DRAFT') {
          <button mat-flat-button (click)="ship()" data-testid="tr-ship">{{ 'inv.ship' | translate }}</button>
        }
        @if (t['status'] === 'IN_TRANSIT') {
          <mat-form-field appearance="outline"><mat-label>{{ 'fin.costCenter' | translate }}</mat-label>
            <input matInput [(ngModel)]="costCenter" data-testid="tr-cc" /></mat-form-field>
          <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'inv.lossReason' | translate }}</mat-label>
            <input matInput [(ngModel)]="reason" data-testid="tr-reason" /></mat-form-field>
          <button mat-flat-button (click)="receive()" data-testid="tr-receive">{{ 'inv.receive' | translate }}</button>
        }
      </div>
    }
  `,
  styles: `.lines { width: 100%; } .lines td, .lines th { padding: 6px 8px; } .lines input { width: 100px; }
    .num { text-align: end; } .actions { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; margin: 16px 0; }
    .grow { flex: 1; min-width: 260px; }`,
})
export class TransferDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = INV_TABS;
  protected readonly fmt = qty;
  protected readonly transfer = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected received: Received[] = [];
  protected costCenter = '';
  protected reason = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`inventory/transfers/${id}`).subscribe({ next: (t) => this.show(t),
        error: (e) => this.notify.error(e) }));
    });
  }

  private show(t: Row): void {
    const lines = ((t['lines'] as Row[]) ?? []).filter((l) => t['status'] === 'DRAFT' || l['lot_id']);
    this.received = lines.map(() => ({ qty: null, weight: null }));
    this.transfer.set(t);
    this.lines.set(lines);
  }

  ship(): void {
    this.api.post<Row>(`inventory/transfers/${this.id()}/ship`).subscribe({ next: (t) => this.show(t),
      error: (e) => this.notify.error(e) });
  }

  receive(): void {
    const lines = this.lines().map((l, i) => ({ l, r: this.received[i] })).filter((x) => x.r.qty !== null)
      .map((x) => ({ lineId: x.l['id'], qtyPrimary: x.r.qty, qtySecondary: x.r.weight }));
    this.api.post<Row>(`inventory/transfers/${this.id()}/receive`, { lines, costCenter: this.costCenter || null,
      reason: this.reason || null }).subscribe({ next: (t) => this.show(t), error: (e) => this.notify.error(e) });
  }
}
