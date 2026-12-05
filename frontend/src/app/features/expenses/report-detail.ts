import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { EXP_TABS, Row } from './expenses.routes';

/** Expense report: lines and receipts (draft), submission, manager approval, accounting control, reimbursement. */
@Component({
  selector: 'erp-expense-report',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="expenses" prefix="exp" [tabs]="tabs" />
    @if (r(); as r) {
      <erp-page-header [title]="r['number'] + ' — ' + r['title']" icon="receipt" [subtitle]="$any(r['employee_name'])">
        <erp-status data-testid="exp-status" [status]="r['status']" [label]="'exp.status.' + r['status'] | translate" />
      </erp-page-header>
      <div class="facts">
        <div class="erp-card"><span>{{ 'fin.amount' | translate }}</span><strong data-testid="exp-total">{{ money(r['total']) }}</strong></div>
        @if (r['decision_comment']) { <div class="erp-card"><span>{{ 'qua.comment' | translate }}</span><strong>{{ r['decision_comment'] }}</strong></div> }
      </div>
      <table class="lines" data-testid="exp-lines">
        <thead><tr><th>{{ 'exp.date' | translate }}</th><th>{{ 'exp.category' | translate }}</th><th>{{ 'exp.description' | translate }}</th>
          <th>{{ 'fin.amount' | translate }}</th><th>{{ 'exp.vat' | translate }}</th><th>{{ 'exp.receipt' | translate }}</th><th></th></tr></thead>
        <tbody>
          @for (l of lines(); track l['id']; let i = $index) {
            <tr data-testid="exp-line">
              <td>{{ l['expense_date'] }}</td><td>{{ 'exp.cat.' + l['category'] | translate }}</td>
              <td>{{ l['description'] }} @if (l['over_policy']) { <mat-icon class="warn" [title]="'exp.overPolicy' | translate">warning</mat-icon> }</td>
              <td class="num">{{ money(l['amount']) }}</td><td class="num">{{ money(l['vat']) }}</td>
              <td>
                @if (l['receipt']) { <mat-icon data-testid="exp-receipt-ok">task</mat-icon> }
                @else if (r['status'] === 'DRAFT') {
                  <input type="file" [attr.data-testid]="'exp-receipt-' + i" (change)="receipt(l, $event)" />
                }
              </td>
              <td>@if (r['status'] === 'DRAFT') {
                <button mat-icon-button (click)="remove(l)" [attr.aria-label]="'exp.remove' | translate"><mat-icon>delete</mat-icon></button> }</td>
            </tr>
          }
        </tbody>
      </table>
      @if (r['status'] === 'DRAFT') {
        <section class="erp-card row">
          <input type="date" [(ngModel)]="line.date" data-testid="line-date" />
          <select [(ngModel)]="line.category" data-testid="line-category">
            @for (c of categories; track c) { <option [value]="c">{{ 'exp.cat.' + c | translate }}</option> }
          </select>
          <input class="grow" [(ngModel)]="line.description" [placeholder]="'exp.description' | translate" data-testid="line-description" />
          @if (line.category === 'MILEAGE') {
            <input type="number" [(ngModel)]="line.quantity" placeholder="km" data-testid="line-km" />
          } @else {
            <input type="number" [(ngModel)]="line.amount" [placeholder]="'fin.amount' | translate" data-testid="line-amount" />
            <input type="number" [(ngModel)]="line.vat" [placeholder]="'exp.vat' | translate" data-testid="line-vat" />
          }
          <input [(ngModel)]="line.justification" [placeholder]="'exp.justification' | translate" data-testid="line-justification" />
          <button mat-stroked-button (click)="addLine()" data-testid="line-add"><mat-icon>add</mat-icon>{{ 'exp.addLine' | translate }}</button>
        </section>
        <section class="erp-card row">
          <button mat-flat-button (click)="act('submit', {})" data-testid="exp-submit"><mat-icon>send</mat-icon>{{ 'exp.submit' | translate }}</button>
        </section>
      }
      @if (r['status'] === 'SUBMITTED') {
        <section class="erp-card row">
          <input class="grow" [(ngModel)]="comment" [placeholder]="'qua.comment' | translate" data-testid="exp-comment" />
          <button mat-flat-button (click)="act('approval', { approve: true, comment })" data-testid="exp-approve"><mat-icon>check</mat-icon>{{ 'qua.accept' | translate }}</button>
          <button mat-stroked-button (click)="act('approval', { approve: false, comment })" data-testid="exp-reject"><mat-icon>close</mat-icon>{{ 'qua.reject' | translate }}</button>
        </section>
      }
      @if (r['status'] === 'APPROVED') {
        <section class="erp-card row">
          <button mat-flat-button (click)="act('control', {})" data-testid="exp-check"><mat-icon>fact_check</mat-icon>{{ 'exp.check' | translate }}</button>
        </section>
      }
      @if (r['status'] === 'CHECKED') {
        <section class="erp-card row">
          <button mat-flat-button (click)="act('payment', {})" data-testid="exp-pay"><mat-icon>account_balance</mat-icon>{{ 'exp.pay' | translate }}</button>
        </section>
      }
    }
  `,
  styles: [QUA_STYLES, `
    .lines { width: 100%; border-collapse: collapse; margin: 12px 0; }
    .lines th, .lines td { padding: 6px 8px; border-bottom: 1px solid var(--erp-border, #e5e7eb); text-align: start; }
    .lines .num { text-align: end; }
    .warn { color: #b45309; vertical-align: middle; font-size: 18px; }
  `],
})
export class ExpenseReportDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = EXP_TABS;
  protected readonly money = amount;
  protected readonly categories = ['MEAL', 'HOTEL', 'TRANSPORT', 'MILEAGE', 'OTHER'];
  protected readonly r = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected comment = '';
  protected line = this.emptyLine();

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private emptyLine() {
    return { date: new Date().toISOString().slice(0, 10), category: 'MEAL', description: '', quantity: null as number | null,
      amount: null as number | null, vat: null as number | null, justification: '' };
  }

  private set(r: Row): void {
    this.r.set(r);
    this.lines.set((r['lines'] as Row[]) ?? []);
  }

  private load(id: string): void {
    this.api.get<Row>(`expenses/reports/${id}`).subscribe({ next: (r) => this.set(r), error: (e) => this.notify.error(e) });
  }

  addLine(): void {
    const l = this.line;
    this.api.post<Row>(`expenses/reports/${this.id()}/lines`, { date: l.date, category: l.category, description: l.description,
      quantity: l.category === 'MILEAGE' ? l.quantity : null, amount: l.category === 'MILEAGE' ? null : l.amount,
      vat: l.category === 'MILEAGE' ? 0 : (l.vat ?? 0), justification: l.justification || null }).subscribe({
      next: (r) => { this.set(r); this.line = this.emptyLine(); }, error: (e) => this.notify.error(e) });
  }

  remove(l: Row): void {
    this.api.delete<Row>(`expenses/reports/${this.id()}/lines/${l['id']}`).subscribe({ next: (r) => this.set(r),
      error: (e) => this.notify.error(e) });
  }

  receipt(l: Row, ev: Event): void {
    const file = (ev.target as HTMLInputElement).files?.[0];
    if (file) {
      this.api.upload<Row>(`expenses/reports/${this.id()}/lines/${l['id']}/receipt`, file).subscribe({
        next: () => this.load(this.id()), error: (e) => this.notify.error(e) });
    }
  }

  act(action: string, body: Row): void {
    this.api.post<Row>(`expenses/reports/${this.id()}/${action}`, body).subscribe({ next: (r) => this.set(r),
      error: (e) => this.notify.error(e) });
  }
}
