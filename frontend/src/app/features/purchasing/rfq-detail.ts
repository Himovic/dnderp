import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatRadioModule } from '@angular/material/radio';
import { TranslatePipe } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

/** Consultation: quotes, comparison and motivated award (PCI 2). */
@Component({
  selector: 'erp-rfq-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, FormsModule, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatInputModule, MatRadioModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    @if (rfq(); as r) {
      <h1>{{ r['number'] }} · <span data-testid="rfq-status">{{ r['status'] }}</span></h1>
      <p>{{ 'pur.requiredQuotes' | translate: { n: r['requiredQuotes'] } }}</p>
      <mat-radio-group [(ngModel)]="selected">
        <table class="quotes" data-testid="quotes">
          <tr><th></th><th>{{ 'fin.partner' | translate }}</th><th>{{ 'fin.reference' | translate }}</th>
            <th>{{ 'pur.deliveryDays' | translate }}</th><th>{{ 'fin.amount' | translate }}</th></tr>
          @for (q of quotes(); track q['id']; let first = $first) {
            <tr data-testid="quote-row" [class.best]="first">
              <td><mat-radio-button [value]="q['id']" [attr.data-testid]="'quote-select-' + $index" /></td>
              <td>{{ q['supplierName'] }}</td><td>{{ q['supplier_reference'] }}</td><td>{{ q['delivery_days'] }}</td>
              <td class="num">{{ q['total'] }}</td>
            </tr>
          }
        </table>
      </mat-radio-group>
      @if (r['status'] === 'OPEN') {
        <h2>{{ 'pur.addQuote' | translate }}</h2>
        <div class="row">
          <mat-form-field appearance="outline"><mat-label>{{ 'pur.supplierCode' | translate }}</mat-label>
            <input matInput [(ngModel)]="supplier" data-testid="quote-supplier" /></mat-form-field>
          @for (l of reqLines(); track l['id']; let i = $index) {
            <mat-form-field appearance="outline"><mat-label>{{ 'pur.unitPrice' | translate }} #{{ l['line_no'] }}</mat-label>
              <input matInput type="number" [(ngModel)]="prices[i]" [attr.data-testid]="'quote-price-' + i" /></mat-form-field>
          }
          <mat-form-field appearance="outline"><mat-label>{{ 'pur.deliveryDays' | translate }}</mat-label>
            <input matInput type="number" [(ngModel)]="days" /></mat-form-field>
          <mat-checkbox [(ngModel)]="noConflict" data-testid="quote-no-conflict">{{ 'pur.noConflict' | translate }}</mat-checkbox>
          <button mat-stroked-button (click)="addQuote()" data-testid="quote-add">{{ 'common.add' | translate }}</button>
        </div>
        <div class="row">
          <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'pur.decisionReason' | translate }}</mat-label>
            <input matInput [(ngModel)]="reason" data-testid="award-reason" /></mat-form-field>
          <button mat-flat-button (click)="award()" [disabled]="!selected" data-testid="award">{{ 'pur.award' | translate }}</button>
        </div>
      } @else {
        <p>{{ 'pur.decisionReason' | translate }} : {{ r['decision_reason'] }}</p>
      }
    }
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; } .grow { flex: 1; }
    .quotes td, .quotes th { padding: 4px 10px; } .num { text-align: end; } .best { font-weight: 600; }`,
})
export class RfqDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly lookup = inject(Lookup);
  protected readonly tabs = PUR_TABS;
  protected readonly rfq = signal<Row | null>(null);
  protected readonly quotes = signal<Row[]>([]);
  protected readonly reqLines = signal<Row[]>([]);
  protected selected = '';
  protected supplier = '';
  protected prices: (number | null)[] = [];
  protected days: number | null = null;
  protected noConflict = false;
  protected reason = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`purchasing/rfqs/${id}`).subscribe({
      next: (r) => {
        this.rfq.set(r);
        this.quotes.set((r['quotes'] as Row[]) ?? []);
        this.api.get<Row>(`purchasing/requisitions/${r['requisition_id']}`).subscribe({
          next: (req) => this.reqLines.set((req['lines'] as Row[]) ?? []), error: () => undefined,
        });
      },
      error: (e) => this.notify.error(e),
    });
  }

  async addQuote(): Promise<void> {
    try {
      const supplierId = await this.lookup.partner(this.supplier);
      const prices: Record<string, number | null> = {};
      this.reqLines().forEach((l, i) => (prices[String(l['id'])] = this.prices[i] ?? null));
      await firstValueFrom(this.api.post(`purchasing/rfqs/${this.id()}/quotes`, {
        supplierId, supplierReference: null, receivedAt: null, deliveryDays: this.days, validUntil: null,
        noConflictOfInterest: this.noConflict, prices, documentId: null,
      }));
      this.supplier = '';
      this.prices = [];
      this.noConflict = false;
      this.load(this.id());
    } catch (e) {
      this.notify.error(e);
    }
  }

  award(): void {
    this.api.post(`purchasing/rfqs/${this.id()}/award`, { quoteId: this.selected, reason: this.reason }).subscribe({
      next: () => { this.notify.ok('pur.awarded'); this.load(this.id()); },
      error: (e) => this.notify.error(e),
    });
  }
}
