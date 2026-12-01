import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { Row } from './crm.routes';

/** Opportunity (SCE-012): qualification, activities, stage moves and conversion into a customer. */
@Component({
  selector: 'erp-opportunity',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, StatusChip, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule,
    MatSelectModule, TranslatePipe],
  template: `
    @if (opp(); as o) {
      <erp-page-header [title]="o['title'] + ''" icon="handshake" [subtitle]="o['number'] + ' · ' + o['prospect_name'] + ' · ' + money(o['amount']) + ' DA'">
        <erp-status data-testid="opp-stage" [status]="o['stage']" [label]="'crm.stage.' + o['stage'] | translate" />
      </erp-page-header>
      @if (o['partner_code']) {
        <p class="erp-card ok" data-testid="opp-partner">{{ 'crm.customerCreated' | translate }} {{ o['partner_code'] }} ({{ 'status.' + o['partner_status'] | translate }})</p>
      }
      <section class="erp-card row">
        <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'crm.comment' | translate }}</mat-label>
          <input matInput [(ngModel)]="comment" data-testid="opp-comment" /></mat-form-field>
        @for (s of moves; track s) {
          <button mat-stroked-button (click)="move(s)" [attr.data-testid]="'opp-move-' + s">{{ 'crm.stage.' + s | translate }}</button>
        }
      </section>
      <h2>{{ 'crm.activities' | translate }}</h2>
      <section class="erp-card row">
        <mat-form-field appearance="outline" class="small"><mat-label>{{ 'crm.kind' | translate }}</mat-label>
          <mat-select [(ngModel)]="kind" data-testid="act-kind">
            @for (k of kinds; track k) { <mat-option [value]="k">{{ 'crm.kinds.' + k | translate }}</mat-option> }
          </mat-select></mat-form-field>
        <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'crm.subject' | translate }}</mat-label>
          <input matInput [(ngModel)]="subject" data-testid="act-subject" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'crm.due' | translate }}</mat-label>
          <input matInput type="datetime-local" [(ngModel)]="due" data-testid="act-due" /></mat-form-field>
        <button mat-flat-button (click)="plan()" data-testid="act-plan">{{ 'crm.plan' | translate }}</button>
      </section>
      <table class="lines" data-testid="activities">
        @for (a of list('activities'); track a['id']) {
          <tr data-testid="activity"><td>{{ 'crm.kinds.' + a['kind'] | translate }}</td><td>{{ a['subject'] }}</td>
            <td>{{ str(a['due_at']).substring(0, 16).replace('T', ' ') }}</td>
            <td>@if (!a['done_at']) { <button mat-button (click)="done(a)" data-testid="act-done">{{ 'crm.done' | translate }}</button> }
              @else { ✓ }</td></tr>
        }
      </table>
      @if (o['stage'] === 'PROPOSAL' || o['stage'] === 'NEGOTIATION') {
        <h2>{{ 'crm.convert' | translate }}</h2>
        <section class="erp-card row">
          <mat-form-field appearance="outline" class="small"><mat-label>{{ 'sal.code' | translate }}</mat-label>
            <input matInput [(ngModel)]="code" data-testid="conv-code" /></mat-form-field>
          <mat-form-field appearance="outline"><mat-label>RC</mat-label><input matInput [(ngModel)]="rc" data-testid="conv-rc" /></mat-form-field>
          <mat-form-field appearance="outline"><mat-label>NIF</mat-label><input matInput [(ngModel)]="nif" data-testid="conv-nif" /></mat-form-field>
          <button mat-flat-button (click)="convert()" data-testid="conv-run"><mat-icon>person_add</mat-icon>{{ 'crm.convert' | translate }}</button>
        </section>
      }
    }
  `,
  styles: `.row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 8px 0; }
    .grow { flex: 1; min-width: 220px; } .small { width: 150px; } .lines td { padding: 6px 8px; }
    .ok { border-inline-start: 4px solid var(--erp-success); padding: 10px 14px; }`,
})
export class Opportunity {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly money = amount;
  protected readonly moves = ['QUALIFIED', 'PROPOSAL', 'NEGOTIATION', 'LOST'];
  protected readonly kinds = ['CALL', 'MEETING', 'VISIT', 'EMAIL', 'TASK'];
  protected readonly opp = signal<Row | null>(null);
  protected comment = '';
  protected kind = 'CALL';
  protected subject = '';
  protected due = '';
  protected code = '';
  protected rc = '';
  protected nif = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`crm/opportunities/${id}`).subscribe({ next: (o) => this.opp.set(o),
        error: (e) => this.notify.error(e) }));
    });
  }

  protected list(key: string): Row[] {
    return (this.opp()?.[key] as Row[]) ?? [];
  }

  protected str(v: unknown): string {
    return String(v ?? '');
  }

  private run(path: string, body: unknown): void {
    this.api.post<Row>(path, body).subscribe({ next: (o) => this.opp.set(o), error: (e) => this.notify.error(e) });
  }

  move(stage: string): void {
    this.run(`crm/opportunities/${this.id()}/stage`, { stage, comment: this.comment || null });
  }

  plan(): void {
    this.run(`crm/opportunities/${this.id()}/activities`, { kind: this.kind, subject: this.subject,
      dueAt: this.due ? new Date(this.due).toISOString() : null });
  }

  done(a: Row): void {
    this.run(`crm/activities/${a['id']}/done`, { outcome: null });
  }

  convert(): void {
    this.run(`crm/opportunities/${this.id()}/convert`, { code: this.code, legalName: null, legalForm: 'SARL', rc: this.rc,
      nif: this.nif, nis: null, paymentTermsDays: 30, priceGroup: null });
  }
}
