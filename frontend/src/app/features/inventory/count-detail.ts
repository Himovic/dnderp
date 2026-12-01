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
import { INV_TABS, Row, qty } from './inventory.routes';

interface Entry {
  qty: number | null;
  weight: number | null;
}

/** Count sheet: counted quantities (blind: book quantities hidden), then validation of the differences by another user. */
@Component({
  selector: 'erp-count-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    @if (session(); as s) {
      <erp-page-header [title]="s['number'] + ''" icon="fact_check" [subtitle]="'inv.countKind.' + s['kind'] | translate">
        <erp-status data-testid="count-status" [status]="s['status']" [label]="'inv.countStatus.' + s['status'] | translate" />
      </erp-page-header>
      @if (s['blindHidden']) { <p class="hint" data-testid="count-blind-hint">{{ 'inv.blindHint' | translate }}</p> }
      <table class="lines" data-testid="count-lines">
        <tr><th>{{ 'inv.location' | translate }}</th><th>{{ 'pur.item' | translate }}</th><th>{{ 'pur.lot' | translate }}</th>
          @if (!s['blindHidden']) { <th>{{ 'inv.book' | translate }}</th><th>{{ 'inv.bookWeight' | translate }}</th> }
          <th>{{ 'inv.counted' | translate }}</th><th>{{ 'field.realWeight' | translate }}</th>
          @if (!s['blindHidden']) { <th>{{ 'inv.difference' | translate }}</th> }</tr>
        @for (l of lines(); track l['id']; let i = $index) {
          <tr data-testid="count-line"><td>{{ l['location_code'] }}</td><td>{{ l['item_code'] }}</td><td>{{ l['lot_number'] }}</td>
            @if (!s['blindHidden']) { <td class="num">{{ fmt(l['expected_primary']) }}</td><td class="num">{{ fmt(l['expected_secondary']) }}</td> }
            @if (s['status'] === 'OPEN') {
              <td><input type="number" [(ngModel)]="entries[i].qty" [attr.data-testid]="'count-qty-' + i" /></td>
              <td><input type="number" [(ngModel)]="entries[i].weight" [attr.data-testid]="'count-weight-' + i" /></td>
            } @else {
              <td class="num">{{ fmt(l['counted_primary']) }}</td><td class="num">{{ fmt(l['counted_secondary']) }}</td>
            }
            @if (!s['blindHidden']) {
              <td class="num" [class.neg]="diff(l) < 0" [attr.data-testid]="'count-diff-' + i">{{ l['counted_primary'] === null ? '' : fmt(diff(l)) }}</td>
            }
          </tr>
        }
      </table>
      @if (s['status'] === 'OPEN') {
        <div class="actions">
          <button mat-stroked-button (click)="save()" data-testid="count-save">{{ 'common.save' | translate }}</button>
          <mat-form-field appearance="outline"><mat-label>{{ 'fin.costCenter' | translate }}</mat-label>
            <input matInput [(ngModel)]="costCenter" data-testid="count-cc" /></mat-form-field>
          <button mat-flat-button (click)="validate()" data-testid="count-validate">{{ 'inv.validateCount' | translate }}</button>
        </div>
      } @else {
        <p data-testid="count-result">{{ 'inv.adjustmentValue' | translate }} : {{ money(s['adjustment_value']) }} DA ·
          {{ s['validated_by'] }}</p>
      }
    }
  `,
  styles: `.lines { width: 100%; } .lines td, .lines th { padding: 6px 8px; } .lines input { width: 100px; }
    .num { text-align: end; } .neg { color: var(--erp-danger); font-weight: 600; }
    .hint { color: var(--mat-sys-on-surface-variant); }
    .actions { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; margin: 16px 0; }`,
})
export class CountDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = INV_TABS;
  protected readonly fmt = qty;
  protected readonly money = amount;
  protected readonly session = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected entries: Entry[] = [];
  protected costCenter = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`inventory/counts/${id}`).subscribe({
      next: (s) => {
        const lines = (s['lines'] as Row[]) ?? [];
        this.entries = lines.map((l) => ({ qty: l['counted_primary'] as number | null,
          weight: l['counted_secondary'] as number | null }));
        this.session.set(s);
        this.lines.set(lines);
      },
      error: (e) => this.notify.error(e),
    });
  }

  diff(l: Row): number {
    return Number(l['counted_primary'] ?? 0) - Number(l['expected_primary'] ?? 0);
  }

  save(): void {
    const entries = this.lines().map((l, i) => ({ l, e: this.entries[i] })).filter((x) => x.e.qty !== null)
      .map((x) => ({ lineId: x.l['id'], countedPrimary: x.e.qty, countedSecondary: x.e.weight, clientRef: null }));
    this.api.post(`inventory/counts/${this.id()}/entries`, { entries }).subscribe({
      next: () => {
        this.notify.ok('common.saved');
        this.load(this.id());
      },
      error: (e) => this.notify.error(e),
    });
  }

  validate(): void {
    this.api.post(`inventory/counts/${this.id()}/validate`, { costCenter: this.costCenter || null }).subscribe({
      next: () => this.load(this.id()),
      error: (e) => this.notify.error(e),
    });
  }
}
