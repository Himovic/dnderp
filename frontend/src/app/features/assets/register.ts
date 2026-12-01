import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { amount } from '../../shared/simple-table';

interface AssetRow {
  id: string;
  code: string;
  label: string;
  category_code: string;
  status: string;
  in_service_date: string;
  acquisition_cost: number;
  accumulated: number;
  net_book_value: number;
}

@Component({
  selector: 'erp-asset-register',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DataTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, TranslatePipe],
  template: `
    <h1>{{ 'ast.register' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'ast.asOf' | translate }}</mat-label>
        <input matInput type="date" [ngModel]="asOf()" (ngModelChange)="asOf.set($event)" /></mat-form-field>
      <button mat-stroked-button (click)="runDepreciation()" data-testid="depreciation-run">{{ 'ast.runDepreciation' | translate }}</button>
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="asset-register" (rowClick)="select($event)" />
    }
    @if (selected(); as a) {
      <p>{{ a.code }} — {{ a.label }} ({{ 'ast.status.' + a.status | translate }})</p>
      @if (a.status === 'DRAFT') {
        <button mat-flat-button (click)="activate(a)" data-testid="asset-activate">{{ 'ast.activate' | translate }}</button>
      }
    }
    <h2>{{ 'ast.new' | translate }}</h2>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.code' | translate }}</mat-label><input matInput [(ngModel)]="form.code" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.label' | translate }}</mat-label><input matInput [(ngModel)]="form.label" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'ast.category' | translate }}</mat-label>
        <mat-select [(ngModel)]="form.categoryCode">
          @for (c of categories(); track c['code']) { <mat-option [value]="c['code']">{{ c['label_fr'] }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'ast.cost' | translate }}</mat-label><input matInput type="number" [(ngModel)]="form.cost" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'ast.inService' | translate }}</mat-label><input matInput type="date" [(ngModel)]="form.inServiceDate" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.costCenter' | translate }}</mat-label><input matInput [(ngModel)]="form.costCenter" /></mat-form-field>
      <button mat-flat-button (click)="create()">{{ 'common.save' | translate }}</button>
    </div>
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }`,
})
export class Register {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly asOf = signal(new Date().toISOString().substring(0, 10));
  private readonly reload = signal(0);
  protected readonly key = computed(() => `${this.asOf()}|${this.reload()}|${this.company.current()?.id}`);
  protected readonly selected = signal<AssetRow | null>(null);
  protected readonly categories = signal<Record<string, string>[]>([]);
  protected form = { code: '', label: '', categoryCode: 'MACHINERY', cost: null as number | null,
    inServiceDate: new Date().toISOString().substring(0, 10), costCenter: '' };
  protected readonly columns: Column<AssetRow>[] = [
    { key: 'code', label: 'fin.code', value: (a) => a.code },
    { key: 'label', label: 'fin.label', value: (a) => a.label },
    { key: 'category', label: 'ast.category', value: (a) => a.category_code },
    { key: 'inService', label: 'ast.inService', value: (a) => a.in_service_date },
    { key: 'cost', label: 'ast.cost', value: (a) => amount(a.acquisition_cost) },
    { key: 'accumulated', label: 'ast.accumulated', value: (a) => amount(a.accumulated) },
    { key: 'nbv', label: 'ast.nbv', value: (a) => amount(a.net_book_value) },
    { key: 'status', label: 'field.status', value: (a) => this.translate.instant('ast.status.' + a.status),
      status: (a) => String(a.status) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<AssetRow>>(`assets/companies/${this.company.current()?.id}/register`,
      { asOf: this.asOf(), page: r.page, size: r.size });

  constructor() {
    this.api.get<Record<string, string>[]>('assets/categories').subscribe({ next: (c) => this.categories.set(c), error: () => undefined });
  }

  select(a: AssetRow): void {
    this.selected.set(a);
  }

  create(): void {
    const today = this.form.inServiceDate;
    this.api.post(`assets/companies/${this.company.current()?.id}/assets`, {
      ...this.form, acquisitionDate: today, location: null, barcode: null, siteId: null,
    }).subscribe({ next: () => { this.notify.ok('common.saved'); this.reload.update((v) => v + 1); }, error: (e) => this.notify.error(e) });
  }

  activate(a: AssetRow): void {
    this.api.post(`assets/assets/${a.id}/activate`).subscribe({
      next: () => { this.notify.ok('ast.activated'); this.selected.set(null); this.reload.update((v) => v + 1); },
      error: (e) => this.notify.error(e),
    });
  }

  runDepreciation(): void {
    this.api.post(`assets/companies/${this.company.current()?.id}/depreciation-runs`, {},
      { periodEnd: this.asOf() }).subscribe({
      next: () => { this.notify.ok('ast.depreciationPosted'); this.reload.update((v) => v + 1); },
      error: (e) => this.notify.error(e),
    });
  }
}
