import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { StatusChip } from '../../shared/status-chip';
import { TranslatePipe } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

/** Requisition: submission to the approval circuit, then consultation or order by the buyer. */
@Component({
  selector: 'erp-requisition-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusChip, TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    @if (req(); as r) {
      <h1 data-testid="req-number">{{ r['number'] }} — {{ r['description'] }}</h1>
      <p><erp-status data-testid="req-status" [status]="r['status']" [label]="'pur.status.' + r['status'] | translate" /> ·
        {{ 'fin.costCenter' | translate }} {{ r['cost_center'] }} · {{ 'pur.requester' | translate }} {{ r['requester'] }} ·
        {{ 'fin.amount' | translate }} {{ r['estimated_total'] }}</p>
      <p class="muted">{{ r['justification'] }}</p>
      <erp-simple-table [columns]="lineColumns" [rows]="lines()" testId="req-lines" />
      @if (tasks().length) {
        <h2>{{ 'pur.approvals' | translate }}</h2>
        <erp-simple-table [columns]="taskColumns" [rows]="tasks()" testId="req-tasks" />
      }
      <div class="actions">
        @if (r['status'] === 'DRAFT' || r['status'] === 'REJECTED') {
          <button mat-flat-button (click)="submit()" data-testid="req-submit">{{ 'pur.submit' | translate }}</button>
        }
        @if (r['status'] === 'APPROVED') {
          <button mat-stroked-button (click)="consult()" data-testid="req-rfq">{{ 'pur.consult' | translate }}</button>
          <mat-form-field appearance="outline"><mat-label>{{ 'pur.supplierCode' | translate }}</mat-label>
            <input matInput [(ngModel)]="supplier" data-testid="order-supplier" /></mat-form-field>
          <mat-form-field appearance="outline"><mat-label>{{ 'pur.expectedDate' | translate }}</mat-label>
            <input matInput type="date" [(ngModel)]="expected" data-testid="order-expected" /></mat-form-field>
          <button mat-flat-button (click)="order()" data-testid="order-create">{{ 'pur.createOrder' | translate }}</button>
        }
      </div>
    }
  `,
  styles: `.actions { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; margin-top: 16px; }
    .muted { opacity: 0.75; }`,
})
export class RequisitionDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly lookup = inject(Lookup);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = PUR_TABS;
  protected readonly req = signal<Row | null>(null);
  protected readonly lines = signal<Row[]>([]);
  protected readonly tasks = signal<Row[]>([]);
  protected supplier = '';
  protected expected = '';
  protected readonly lineColumns: SimpleColumn<Row>[] = [
    { key: 'line', label: '#', value: (l) => l['line_no'] },
    { key: 'item', label: 'pur.item', value: (l) => l['item_code'] ?? l['item_id'] },
    { key: 'specs', label: 'pur.specifications', value: (l) => l['specifications'] },
    { key: 'qty', label: 'field.pieces', value: (l) => l['qty_primary'], numeric: true },
    { key: 'qty2', label: 'field.realWeight', value: (l) => l['qty_secondary'], numeric: true },
    { key: 'price', label: 'pur.estimatedPrice', value: (l) => l['estimated_price'], numeric: true },
  ];
  protected readonly taskColumns: SimpleColumn<Row>[] = [
    { key: 'step', label: 'pur.step', value: (t) => t['stepName'] },
    { key: 'role', label: 'pur.approverRole', value: (t) => t['approverRole'] },
    { key: 'status', label: 'field.status', value: (t) => t['status'] },
    { key: 'by', label: 'fin.validatedBy', value: (t) => t['decidedBy'] ?? '' },
  ];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`purchasing/requisitions/${id}`).subscribe({
      next: (r) => {
        this.req.set(r);
        this.lines.set((r['lines'] as Row[]) ?? []);
        this.tasks.set(((r['workflow'] as Row | null)?.['tasks'] as Row[]) ?? []);
      },
      error: (e) => this.notify.error(e),
    });
  }

  submit(): void {
    this.api.post(`purchasing/requisitions/${this.id()}/submit`).subscribe({
      next: () => { this.notify.ok('pur.submitted'); this.load(this.id()); },
      error: (e) => this.notify.error(e),
    });
  }

  consult(): void {
    this.api.post<Row>('purchasing/rfqs', { requisitionId: this.id(), deadline: null }).subscribe({
      next: (r) => this.router.navigate(['/purchasing/rfqs', r['id']]),
      error: (e) => this.notify.error(e),
    });
  }

  async order(): Promise<void> {
    try {
      const supplierId = await this.lookup.partner(this.supplier);
      const rfqs = await firstValueFrom(this.api.get<{ content: Row[] }>(
        `purchasing/companies/${this.company.current()?.id}/rfqs`, { size: 200 }));
      const awarded = rfqs.content.find((q) => q['requisition_number'] === this.req()?.['number'] && q['status'] === 'AWARDED');
      const po = await firstValueFrom(this.api.post<Row>(`purchasing/companies/${this.company.current()?.id}/orders`, {
        requisitionId: this.id(), supplierId, rfqId: awarded?.['id'] ?? null, contractId: null,
        expectedDate: this.expected || null, lines: null,
      }));
      this.router.navigate(['/purchasing/orders', po['id']]);
    } catch (e) {
      this.notify.error(e);
    }
  }
}
