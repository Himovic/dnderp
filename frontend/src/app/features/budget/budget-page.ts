import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';

type Row = Record<string, unknown>;

@Component({
  selector: 'erp-budget-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <h1>{{ 'domain.budget' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.year' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="year" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'bud.toMonth' | translate }}</mat-label>
        <input matInput type="number" min="1" max="12" [(ngModel)]="toMonth" /></mat-form-field>
      <button mat-flat-button (click)="load()" data-testid="budget-load">{{ 'fin.run' | translate }}</button>
    </div>
    <h2>{{ 'bud.versions' | translate }}</h2>
    <erp-simple-table [columns]="versionColumns" [rows]="versions()" testId="budget-versions" [clickable]="true"
                      (rowClick)="act($event)" />
    <h2>{{ 'bud.vsActual' | translate }}</h2>
    <erp-simple-table [columns]="columns" [rows]="report()" testId="budget-vs-actual" />
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; }`,
})
export class BudgetPage {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly versions = signal<Row[]>([]);
  protected readonly report = signal<Row[]>([]);
  protected year = new Date().getFullYear();
  protected toMonth = new Date().getMonth() + 1;
  protected readonly versionColumns: SimpleColumn<Row>[] = [
    { key: 'code', label: 'fin.code', value: (r) => r['code'] },
    { key: 'label', label: 'fin.label', value: (r) => r['label'] },
    { key: 'status', label: 'field.status', value: (r) => r['status'] },
    { key: 'reference', label: 'bud.reference', value: (r) => (r['reference'] ? '●' : '') },
    { key: 'total', label: 'fin.amount', value: (r) => r['total'], numeric: true },
    { key: 'preparedBy', label: 'bud.preparedBy', value: (r) => r['prepared_by'] },
    { key: 'validatedBy', label: 'fin.validatedBy', value: (r) => r['validated_by'] ?? '' },
  ];
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'account', label: 'fin.account', value: (r) => r['account_prefix'] },
    { key: 'cc', label: 'fin.costCenter', value: (r) => r['cost_center'] || '*' },
    { key: 'annual', label: 'bud.annual', value: (r) => r['annual'], numeric: true },
    { key: 'budget', label: 'bud.budgetToDate', value: (r) => r['budget'], numeric: true },
    { key: 'actual', label: 'bud.actual', value: (r) => r['actual'], numeric: true },
    { key: 'variance', label: 'bud.variance', value: (r) => r['variance'], numeric: true },
    { key: 'consumption', label: 'bud.consumption', value: (r) => (r['consumption'] == null ? '' : `${r['consumption']} %`) },
  ];

  load(): void {
    const id = this.company.current()?.id;
    this.api.get<Row[]>(`budget/companies/${id}/versions`, { fiscalYear: this.year })
      .subscribe({ next: (v) => this.versions.set(v), error: (e) => this.notify.error(e) });
    this.api.get<Row[]>(`budget/companies/${id}/budget-vs-actual`, { fiscalYear: this.year, toMonth: this.toMonth })
      .subscribe({ next: (r) => this.report.set(r), error: (e) => this.notify.error(e) });
  }

  /** Submits a draft or approves a submitted version (another user than the preparer). */
  act(v: Row): void {
    const action = v['status'] === 'DRAFT' ? 'submit' : v['status'] === 'SUBMITTED' ? 'approve' : null;
    if (action) {
      this.api.post(`budget/versions/${v['id']}/${action}`).subscribe({
        next: () => { this.notify.ok('common.saved'); this.load(); }, error: (e) => this.notify.error(e),
      });
    }
  }
}
