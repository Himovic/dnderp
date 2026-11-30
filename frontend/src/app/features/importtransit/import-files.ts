import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';

type Row = Record<string, unknown>;

@Component({
  selector: 'erp-import-files',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DataTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, TranslatePipe],
  template: `
    <h1>{{ 'imp.files' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'imp.orderNumber' | translate }}</mat-label>
        <input matInput [(ngModel)]="orderNumber" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>Incoterm</mat-label>
        <mat-select [(ngModel)]="incoterm">
          @for (i of ['EXW', 'FCA', 'FOB', 'CFR', 'CIF', 'CPT', 'CIP', 'DAP', 'DPU', 'DDP']; track i) { <mat-option [value]="i">{{ i }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.currency' | translate }}</mat-label>
        <mat-select [(ngModel)]="currency"><mat-option value="EUR">EUR</mat-option><mat-option value="USD">USD</mat-option></mat-select>
      </mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.amount' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="amountFx" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'imp.paymentMode' | translate }}</mat-label>
        <mat-select [(ngModel)]="paymentMode">
          @for (m of ['LETTER_OF_CREDIT', 'DOCUMENTARY_COLLECTION', 'FREE_TRANSFER']; track m) {
            <mat-option [value]="m">{{ 'imp.mode.' + m | translate }}</mat-option>
          }
        </mat-select></mat-form-field>
      <button mat-flat-button (click)="create()">{{ 'common.new' | translate }}</button>
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="import-files" (rowClick)="open($event)" />
    }
  `,
  styles: `.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }`,
})
export class ImportFiles {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  protected readonly company = inject(CompanyContext);
  protected readonly key = computed(() => this.company.current()?.id);
  protected orderNumber = '';
  protected incoterm = 'CFR';
  protected currency = 'EUR';
  protected amountFx: number | null = null;
  protected paymentMode = 'LETTER_OF_CREDIT';
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (f) => f['number'] as string },
    { key: 'incoterm', label: 'Incoterm', value: (f) => f['incoterm'] as string },
    { key: 'amount', label: 'fin.amount', value: (f) => `${f['invoice_amount_fx']} ${f['currency']}` },
    { key: 'eta', label: 'imp.eta', value: (f) => (f['eta'] as string) ?? '' },
    { key: 'status', label: 'field.status', value: (f) => f['status'] as string },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`importtransit/companies/${this.company.current()?.id}/files`, { page: r.page, size: r.size });

  async create(): Promise<void> {
    try {
      const orders = await firstValueFrom(this.api.get<Page<Row>>(`purchasing/companies/${this.company.current()?.id}/orders`,
        { size: 500 }));
      const po = orders.content.find((o) => o['number'] === this.orderNumber.trim());
      const f = await firstValueFrom(this.api.post<Row>(`importtransit/companies/${this.company.current()?.id}/files`, {
        purchaseOrderId: po?.['id'] ?? null, incoterm: this.incoterm, currency: this.currency,
        invoiceAmountFx: this.amountFx, paymentMode: this.paymentMode,
      }));
      this.router.navigate(['/importtransit', f['id']]);
    } catch (e) {
      this.notify.error(e);
    }
  }

  open(f: Row): void {
    this.router.navigate(['/importtransit', f['id']]);
  }
}
