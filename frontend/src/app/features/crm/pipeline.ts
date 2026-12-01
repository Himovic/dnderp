import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { Row, STAGES } from './crm.routes';

/** Pipeline board: one column per stage with amount and weighted amount; quick creation of an opportunity. */
@Component({
  selector: 'erp-pipeline',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, TranslatePipe],
  template: `
    <erp-page-header [title]="'crm.pipeline' | translate" icon="groups" [subtitle]="'crm.pipelineHint' | translate" />
    <section class="erp-card form">
      <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'crm.title' | translate }}</mat-label>
        <input matInput [(ngModel)]="title" data-testid="opp-title" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'crm.prospect' | translate }}</mat-label>
        <input matInput [(ngModel)]="prospect" data-testid="opp-prospect" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'fin.amount' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="amountValue" data-testid="opp-amount" /></mat-form-field>
      <button mat-flat-button (click)="create()" data-testid="opp-create"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
    <div class="board" data-testid="pipeline">
      @for (s of stages; track s) {
        <div class="col">
          <header><strong>{{ 'crm.stage.' + s | translate }}</strong>
            <span class="muted">{{ money(total(s, 'amount')) }} · {{ 'crm.weighted' | translate }} {{ money(total(s, 'weighted')) }}</span></header>
          @for (o of byStage(s); track o['id']) {
            <button class="erp-card card" (click)="open(o)" data-testid="opp-card">
              <strong>{{ o['title'] }}</strong><span>{{ o['prospect_name'] }}</span>
              <span class="muted">{{ money(o['amount']) }} DA · {{ o['probability'] }} %</span>
            </button>
          }
        </div>
      }
    </div>
  `,
  styles: `.form { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin-bottom: 16px; }
    .grow { flex: 1; min-width: 240px; } .small { width: 150px; }
    .board { display: grid; grid-template-columns: repeat(6, minmax(200px, 1fr)); gap: 12px; overflow-x: auto; }
    .col { display: flex; flex-direction: column; gap: 8px; } .col header { display: flex; flex-direction: column; gap: 2px; }
    .card { display: flex; flex-direction: column; gap: 4px; text-align: start; padding: 12px; cursor: pointer; font: inherit; color: inherit; }
    .muted { color: var(--mat-sys-on-surface-variant); font-size: 13px; }`,
})
export class Pipeline {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly stages = STAGES;
  protected readonly money = amount;
  protected readonly opportunities = signal<Row[]>([]);
  protected readonly summary = signal<Row[]>([]);
  private readonly byStageMap = computed(() => {
    const m: Record<string, Row[]> = {};
    for (const o of this.opportunities()) {
      (m[o['stage'] as string] ??= []).push(o);
    }
    return m;
  });
  protected title = '';
  protected prospect = '';
  protected amountValue: number | null = null;

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    const id = this.company.current()?.id;
    this.api.get<Page<Row>>(`crm/companies/${id}/opportunities`, { size: 500 })
      .subscribe({ next: (p) => this.opportunities.set(p.content), error: (e) => this.notify.error(e) });
    this.api.get<Row[]>(`crm/companies/${id}/pipeline`).subscribe((s) => this.summary.set(s));
  }

  byStage(s: string): Row[] {
    return this.byStageMap()[s] ?? [];
  }

  total(s: string, key: string): unknown {
    return this.summary().find((x) => x['stage'] === s)?.[key] ?? 0;
  }

  create(): void {
    this.api.post<Row>(`crm/companies/${this.company.current()?.id}/opportunities`, { title: this.title,
      prospectName: this.prospect, amount: this.amountValue }).subscribe({
      next: (o) => this.router.navigate(['/crm', o['id']]),
      error: (e) => this.notify.error(e),
    });
  }

  open(o: Row): void {
    this.router.navigate(['/crm', o['id']]);
  }
}
