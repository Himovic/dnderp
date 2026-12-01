import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { Row, WMS_TABS } from './warehouse.routes';

/** GS1-128 logistic labels (SSCC): printed for a lot, downloadable as ZPL (thermal printer) or PDF. */
@Component({
  selector: 'erp-labels',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule,
    TranslatePipe],
  template: `
    <erp-tab-nav base="warehouse" prefix="wms" [tabs]="tabs" />
    <erp-page-header [title]="'wms.labels' | translate" icon="label" [subtitle]="'wms.labelsHint' | translate" />
    <section class="erp-card form">
      <mat-form-field appearance="outline"><mat-label>{{ 'pur.lot' | translate }}</mat-label>
        <input matInput [(ngModel)]="lotNumber" data-testid="label-lot" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'field.pieces' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="quantity" data-testid="label-qty" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'wms.netWeight' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="weight" data-testid="label-weight" /></mat-form-field>
      <button mat-flat-button (click)="create()" data-testid="label-create"><mat-icon>print</mat-icon>{{ 'wms.print' | translate }}</button>
    </section>
    @if (last(); as l) {
      <section class="erp-card preview" data-testid="label-preview">
        <strong>SSCC {{ l['sscc'] }}</strong><code>{{ l['human_readable'] }}</code>
        <div class="dl">
          <button mat-stroked-button (click)="download(l, 'zpl')" data-testid="label-zpl">ZPL</button>
          <button mat-stroked-button (click)="download(l, 'pdf')" data-testid="label-pdf">PDF</button>
        </div>
      </section>
    }
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="labels-table" (rowClick)="last.set($event)" />
    }
  `,
  styles: `.form { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin-bottom: 16px; }
    .small { width: 130px; } .preview { display: flex; flex-direction: column; gap: 8px; padding: 16px; margin-bottom: 16px; }
    code { font-size: 14px; word-break: break-all; } .dl { display: flex; gap: 8px; }`,
})
export class Labels {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = WMS_TABS;
  protected readonly last = signal<Row | null>(null);
  private readonly version = signal(0);
  protected readonly key = computed(() => `${this.company.current()?.id}/${this.version()}`);
  protected lotNumber = '';
  protected quantity: number | null = null;
  protected weight: number | null = null;
  protected readonly columns: Column<Row>[] = [
    { key: 'sscc', label: 'SSCC', value: (r) => r['sscc'] as string },
    { key: 'lot', label: 'pur.lot', value: (r) => r['lot_number'] as string },
    { key: 'qty', label: 'field.pieces', value: (r) => qty(r['qty_primary']) },
    { key: 'weight', label: 'wms.netWeight', value: (r) => qty(r['net_weight']) },
    { key: 'by', label: 'inv.by', value: (r) => r['printed_by'] as string },
    { key: 'at', label: 'fin.date', value: (r) => String(r['printed_at'] ?? '').substring(0, 16).replace('T', ' ') },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`warehouse/companies/${this.company.current()?.id}/labels`, { page: r.page, size: r.size });

  async create(): Promise<void> {
    const companyId = this.company.current()?.id;
    try {
      const lots = await firstValueFrom(this.api.get<Page<Row>>(`inventory/companies/${companyId}/lots`,
        { q: this.lotNumber.trim(), size: 20 }));
      const lot = lots.content.find((l) => l['lot_number'] === this.lotNumber.trim());
      if (!lot) {
        this.notify.error({ error: { detail: this.translate.instant('wms.unknownLot') } });
        return;
      }
      const label = await firstValueFrom(this.api.post<Row>(`warehouse/companies/${companyId}/labels`,
        { lotId: lot['id'], qtyPrimary: this.quantity, netWeight: this.weight }));
      this.last.set(label);
      this.version.update((v) => v + 1);
    } catch (e) {
      this.notify.error(e);
    }
  }

  download(l: Row, format: 'zpl' | 'pdf'): void {
    this.api.blob(`warehouse/labels/${l['id']}/${format}`).subscribe({
      next: (b) => {
        const a = document.createElement('a');
        a.href = URL.createObjectURL(b);
        a.download = `SSCC-${l['sscc']}.${format}`;
        a.click();
        URL.revokeObjectURL(a.href);
      },
      error: (e) => this.notify.error(e),
    });
  }
}
