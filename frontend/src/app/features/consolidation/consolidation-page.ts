import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';

type Row = Record<string, unknown>;

@Component({
  selector: 'erp-consolidation-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, TranslatePipe],
  template: `
    <h1>{{ 'domain.consolidation' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'cons.perimeter' | translate }}</mat-label>
        <mat-select [(ngModel)]="perimeter">
          @for (p of perimeters(); track p['id']) { <mat-option [value]="p['id']">{{ p['code'] }} — {{ p['label'] }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.from' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="from" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.to' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="to" /></mat-form-field>
      <button mat-flat-button (click)="run()">{{ 'cons.run' | translate }}</button>
      @if (runId()) { <button mat-stroked-button (click)="export()">{{ 'common.export' | translate }}</button> }
    </div>
    @if (summary(); as s) {
      <p>{{ 'cons.balanced' | translate }} : {{ s['balanced'] ? '✓' : '✗' }} ·
        {{ 'cons.icMismatch' | translate }} : {{ s['ic_mismatch'] }} {{ s['currency'] }}</p>
    }
    <erp-simple-table [columns]="columns" [rows]="rows()" testId="consolidated" />
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }`,
})
export class ConsolidationPage {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly perimeters = signal<Row[]>([]);
  protected readonly summary = signal<Row | null>(null);
  protected readonly rows = signal<Row[]>([]);
  protected readonly runId = signal<string | null>(null);
  protected perimeter = '';
  protected from = `${new Date().getFullYear()}-01-01`;
  protected to = `${new Date().getFullYear()}-12-31`;
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'account', label: 'cons.groupAccount', value: (r) => r['account'] },
    { key: 'AGGREGATED', label: 'cons.aggregated', value: (r) => r['AGGREGATED'], numeric: true },
    { key: 'ELIMINATION', label: 'cons.eliminations', value: (r) => r['ELIMINATION'], numeric: true },
    { key: 'TRANSLATION', label: 'cons.translation', value: (r) => r['TRANSLATION'], numeric: true },
    { key: 'MINORITY', label: 'cons.minority', value: (r) => r['MINORITY'], numeric: true },
    { key: 'TOTAL', label: 'cons.total', value: (r) => r['TOTAL'], numeric: true },
  ];

  constructor() {
    this.api.get<Row[]>('consolidation/perimeters').subscribe({
      next: (p) => { this.perimeters.set(p); this.perimeter = String(p[0]?.['id'] ?? ''); },
      error: () => undefined,
    });
  }

  run(): void {
    this.api.post<Row>(`consolidation/perimeters/${this.perimeter}/runs`, {}, { from: this.from, to: this.to }).subscribe({
      next: (s) => {
        this.summary.set(s);
        this.runId.set(String(s['id']));
        const accounts = (s['accounts'] ?? {}) as Record<string, Row>;
        this.rows.set(Object.entries(accounts).map(([account, v]) => ({ account, ...v })));
      },
      error: (e) => this.notify.error(e),
    });
  }

  export(): void {
    this.api.blob(`consolidation/runs/${this.runId()}/export`).subscribe({
      next: (b) => {
        const a = document.createElement('a');
        a.href = URL.createObjectURL(b);
        a.download = `consolidation-${this.runId()}.csv`;
        a.click();
        URL.revokeObjectURL(a.href);
      },
      error: (e) => this.notify.error(e),
    });
  }
}
