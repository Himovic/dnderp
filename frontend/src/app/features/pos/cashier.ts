import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { Row } from './pos.routes';

interface CartLine {
  code: string;
  itemId: string;
  qty: number;
  weight: number | null;
}

/** Cashier screen: scan/enter the item, quantity and weight (scale), payment; closing count; Z by the manager. */
@Component({
  selector: 'erp-cashier',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, StatusChip, FormsModule, MatButtonModule, MatButtonToggleModule, MatIconModule, TranslatePipe],
  template: `
    @if (session(); as s) {
      <erp-page-header [title]="s['register_code'] + ' — ' + s['number']" icon="point_of_sale" [subtitle]="s['cashier'] + ''">
        <erp-status data-testid="pos-status" [status]="s['status']" [label]="'pos.status.' + s['status'] | translate" />
      </erp-page-header>
      @if (s['status'] === 'OPEN') {
        <div class="till">
          <section class="erp-card entry">
            <input [(ngModel)]="code" [placeholder]="'pos.itemCode' | translate" data-testid="pos-item" />
            <div class="pair">
              <input type="number" inputmode="decimal" [(ngModel)]="qty" [placeholder]="'field.pieces' | translate" data-testid="pos-qty" />
              <input type="number" inputmode="decimal" [(ngModel)]="weight" [placeholder]="'pos.scale' | translate" data-testid="pos-weight" />
            </div>
            <button mat-stroked-button (click)="add()" data-testid="pos-add"><mat-icon>add_shopping_cart</mat-icon>{{ 'common.add' | translate }}</button>
            <ul class="cart" data-testid="pos-cart">
              @for (l of cart(); track $index) { <li>{{ l.code }} × {{ l.qty }}{{ l.weight ? ' · ' + l.weight + ' kg' : '' }}</li> }
            </ul>
            <mat-button-toggle-group [(ngModel)]="payment">
              <mat-button-toggle value="CASH" data-testid="pos-cash">{{ 'pos.cash' | translate }}</mat-button-toggle>
              <mat-button-toggle value="CARD" data-testid="pos-card">{{ 'pos.card' | translate }}</mat-button-toggle>
            </mat-button-toggle-group>
            <button mat-flat-button class="big" (click)="pay()" [disabled]="!cart().length" data-testid="pos-pay">{{ 'pos.pay' | translate }}</button>
            @if (last(); as t) { <p data-testid="pos-last">{{ t['number'] }} · {{ money(t['gross']) }} DA</p> }
          </section>
          <section class="erp-card totals" data-testid="pos-totals">
            <span>{{ 'pos.tickets' | translate }} : {{ totals()['tickets'] }}</span>
            <span>{{ 'pos.cash' | translate }} : {{ money(totals()['cash']) }}</span>
            <span>{{ 'pos.card' | translate }} : {{ money(totals()['card']) }}</span>
            <strong>{{ 'sal.total' | translate }} : {{ money(totals()['gross']) }}</strong>
            <input type="number" [(ngModel)]="counted" [placeholder]="'pos.counted' | translate" data-testid="pos-counted" />
            <button mat-stroked-button (click)="close()" data-testid="pos-close"><mat-icon>lock</mat-icon>{{ 'pos.closeCount' | translate }}</button>
          </section>
        </div>
      }
      @if (s['status'] === 'CLOSED') {
        <section class="erp-card totals">
          <span>{{ 'pos.expected' | translate }} : {{ money(s['expected_cash']) }}</span>
          <span>{{ 'pos.counted' | translate }} : {{ money(s['counted_cash']) }}</span>
          <strong data-testid="pos-variance">{{ 'pos.variance' | translate }} : {{ money(s['variance']) }}</strong>
          <input [(ngModel)]="reason" [placeholder]="'pos.varianceReason' | translate" data-testid="pos-reason" />
          <button mat-flat-button (click)="validate()" data-testid="pos-validate">{{ 'pos.validateZ' | translate }}</button>
        </section>
      }
      @if (s['status'] === 'VALIDATED') { <p data-testid="pos-entries">{{ 'pos.posted' | translate }} : {{ s['entry_numbers'] }}</p> }
    }
  `,
  styles: `.till { display: grid; grid-template-columns: 2fr 1fr; gap: 16px; }
    .entry, .totals { display: flex; flex-direction: column; gap: 10px; padding: 16px; }
    input { font-size: 20px; padding: 12px; border-radius: 10px; border: 1px solid var(--mat-sys-outline-variant);
      background: var(--mat-sys-surface-container); color: inherit; width: 100%; box-sizing: border-box; }
    .pair { display: flex; gap: 8px; } .cart { margin: 0; padding-inline-start: 18px; } .big { height: 56px; font-size: 18px; }
    @media (max-width: 800px) { .till { grid-template-columns: 1fr; } }`,
})
export class Cashier {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly lookup = inject(Lookup);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly money = amount;
  protected readonly session = signal<Row | null>(null);
  protected readonly cart = signal<CartLine[]>([]);
  protected readonly last = signal<Row | null>(null);
  protected code = '';
  protected qty: number | null = 1;
  protected weight: number | null = null;
  protected payment = 'CASH';
  protected counted: number | null = null;
  protected reason = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`pos/sessions/${id}`).subscribe({ next: (s) => this.session.set(s), error: (e) => this.notify.error(e) });
  }

  protected totals(): Row {
    return (this.session()?.['totals'] as Row) ?? {};
  }

  async add(): Promise<void> {
    const itemId = await this.lookup.item(this.code);
    if (!itemId || !this.qty) {
      this.notify.error({ error: { detail: this.translate.instant('inv.unknownItem') } });
      return;
    }
    this.cart.update((c) => [...c, { code: this.code, itemId, qty: this.qty ?? 1, weight: this.weight }]);
    this.code = '';
    this.qty = 1;
    this.weight = null;
  }

  pay(): void {
    this.api.post<Row>(`pos/sessions/${this.id()}/tickets`, { payment: this.payment, clientRef: crypto.randomUUID(),
      lines: this.cart().map((l) => ({ itemId: l.itemId, qtyPrimary: l.qty, qtySecondary: l.weight })) }).subscribe({
      next: (t) => {
        this.last.set(t);
        this.cart.set([]);
        this.load(this.id());
      },
      error: (e) => this.notify.error(e),
    });
  }

  close(): void {
    this.api.post<Row>(`pos/sessions/${this.id()}/close`, { amount: this.counted }).subscribe({
      next: (s) => this.session.set(s), error: (e) => this.notify.error(e) });
  }

  validate(): void {
    this.api.post<Row>(`pos/sessions/${this.id()}/validate`, { reason: this.reason || null }).subscribe({
      next: (s) => this.session.set(s), error: (e) => this.notify.error(e) });
  }
}
