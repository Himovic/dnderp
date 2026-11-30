import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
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

/** Import file: domiciliation, documents, shipment, clearance, landed costs and closing. */
@Component({
  selector: 'erp-import-file',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, TranslatePipe],
  template: `
    @if (file(); as f) {
      <h1>{{ f['number'] }} — {{ f['supplierName'] }} · {{ f['status'] }}</h1>
      <p>{{ f['incoterm'] }} · {{ f['invoice_amount_fx'] }} {{ f['currency'] }} · {{ 'imp.mode.' + f['payment_mode'] | translate }}
        · {{ 'imp.domiciliation' | translate }} : {{ f['domiciliation_number'] ?? '—' }}</p>
      @if (missing().length) { <p class="warn">{{ 'imp.missing' | translate }} : {{ missing().join(', ') }}</p> }
      <section class="row">
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.bank' | translate }}</mat-label><input matInput [(ngModel)]="bank" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.domiciliation' | translate }}</mat-label><input matInput [(ngModel)]="dom" /></mat-form-field>
        <button mat-stroked-button (click)="domiciliate()">{{ 'common.save' | translate }}</button>
      </section>
      <section class="row">
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.docType' | translate }}</mat-label>
          <mat-select [(ngModel)]="docType">
            @for (t of docTypes; track t) { <mat-option [value]="t">{{ 'imp.doc.' + t | translate }}</mat-option> }
          </mat-select></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'fin.reference' | translate }}</mat-label><input matInput [(ngModel)]="docRef" /></mat-form-field>
        <button mat-stroked-button (click)="addDocument()">{{ 'common.add' | translate }}</button>
      </section>
      <erp-simple-table [columns]="docColumns" [rows]="documents()" testId="import-documents" />
      <h2>{{ 'imp.clearance' | translate }}</h2>
      <section class="row">
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.declaration' | translate }}</mat-label><input matInput [(ngModel)]="decl.number" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.customsValue' | translate }}</mat-label><input matInput type="number" [(ngModel)]="decl.customsValue" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.duties' | translate }}</mat-label><input matInput type="number" [(ngModel)]="decl.duties" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.importVat' | translate }}</mat-label><input matInput type="number" [(ngModel)]="decl.importVat" /></mat-form-field>
        <button mat-flat-button (click)="clear()">{{ 'imp.clear' | translate }}</button>
      </section>
      <h2>{{ 'imp.costs' | translate }}</h2>
      <section class="row">
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.costKind' | translate }}</mat-label>
          <mat-select [(ngModel)]="cost.kind">
            @for (k of ['FREIGHT', 'INSURANCE', 'TRANSIT', 'PORT', 'STORAGE', 'EXCHANGE', 'OTHER']; track k) {
              <mat-option [value]="k">{{ 'imp.cost.' + k | translate }}</mat-option>
            }
          </mat-select></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'fin.label' | translate }}</mat-label><input matInput [(ngModel)]="cost.label" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'fin.amount' | translate }}</mat-label><input matInput type="number" [(ngModel)]="cost.amount" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'imp.key' | translate }}</mat-label>
          <mat-select [(ngModel)]="cost.allocationKey">
            @for (k of ['VALUE', 'WEIGHT', 'QUANTITY']; track k) { <mat-option [value]="k">{{ 'imp.keys.' + k | translate }}</mat-option> }
          </mat-select></mat-form-field>
        <button mat-stroked-button (click)="addCost()">{{ 'common.add' | translate }}</button>
      </section>
      <erp-simple-table [columns]="costColumns" [rows]="costs()" testId="import-costs" />
      @if (f['status'] === 'CLEARED') {
        <button mat-flat-button (click)="close()">{{ 'imp.close' | translate }}</button>
      }
      @if (landed().length) { <erp-simple-table [columns]="landedColumns" [rows]="landed()" testId="landed" /> }
    }
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; } .warn { color: #b3261e; }`,
})
export class ImportFile {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly file = signal<Row | null>(null);
  protected readonly documents = signal<Row[]>([]);
  protected readonly costs = signal<Row[]>([]);
  protected readonly missing = signal<string[]>([]);
  protected readonly landed = signal<Row[]>([]);
  protected readonly docTypes = ['COMMERCIAL_INVOICE', 'BILL_OF_LADING', 'ORIGIN_CERTIFICATE', 'HEALTH_CERTIFICATE',
    'HALAL_CERTIFICATE', 'PACKING_LIST'];
  protected bank = '';
  protected dom = '';
  protected docType = 'COMMERCIAL_INVOICE';
  protected docRef = '';
  protected decl = { number: '', customsValue: null as number | null, duties: null as number | null,
    importVat: null as number | null };
  protected cost = { kind: 'FREIGHT', label: '', amount: null as number | null, allocationKey: 'VALUE' };
  protected readonly docColumns: SimpleColumn<Row>[] = [
    { key: 'type', label: 'imp.docType', value: (d) => d['doc_type'] },
    { key: 'ref', label: 'fin.reference', value: (d) => d['reference'] },
    { key: 'date', label: 'fin.date', value: (d) => d['received_at'] },
  ];
  protected readonly costColumns: SimpleColumn<Row>[] = [
    { key: 'kind', label: 'imp.costKind', value: (c) => c['kind'] },
    { key: 'label', label: 'fin.label', value: (c) => c['label'] },
    { key: 'key', label: 'imp.key', value: (c) => c['allocation_key'] },
    { key: 'amount', label: 'fin.amount', value: (c) => c['amount'], numeric: true },
  ];
  protected readonly landedColumns: SimpleColumn<Row>[] = [
    { key: 'value', label: 'imp.orderValue', value: (l) => l['receivedValue'], numeric: true },
    { key: 'costs', label: 'imp.costs', value: (l) => l['landedCosts'], numeric: true },
    { key: 'unit', label: 'imp.unitCost', value: (l) => l['unitLandedCost'], numeric: true },
  ];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`importtransit/files/${id}`).subscribe({
      next: (f) => {
        this.file.set(f);
        this.documents.set((f['documents'] as Row[]) ?? []);
        this.costs.set((f['costs'] as Row[]) ?? []);
        this.missing.set((f['missingDocuments'] as string[]) ?? []);
      },
      error: (e) => this.notify.error(e),
    });
  }

  private call(path: string, body: unknown): void {
    this.api.post(`importtransit/files/${this.id()}/${path}`, body).subscribe({
      next: () => this.load(this.id()), error: (e) => this.notify.error(e),
    });
  }

  domiciliate(): void {
    this.call('domiciliation', { bank: this.bank, number: this.dom, date: new Date().toISOString().substring(0, 10) });
  }

  addDocument(): void {
    this.call('documents', { docType: this.docType, reference: this.docRef, documentId: null, receivedAt: null });
  }

  clear(): void {
    this.call('clearance', { ...this.decl, date: new Date().toISOString().substring(0, 10), customsOffice: null,
      otherTaxes: null, brokerId: null });
  }

  addCost(): void {
    this.call('costs', { ...this.cost, partnerId: null, counterAccount: null, reference: null });
  }

  close(): void {
    this.api.post<Row>(`importtransit/files/${this.id()}/close`).subscribe({
      next: (r) => { this.landed.set((r['lines'] as Row[]) ?? []); this.load(this.id()); },
      error: (e) => this.notify.error(e),
    });
  }
}
