import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { DecimalPipe } from '@angular/common';
import { of } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { download } from '../admin/audit';

interface DocumentRow {
  id: string;
  entityType: string;
  entityId: string;
  docType: string;
  title: string;
  currentVersion: number;
  filename: string;
  contentType: string;
  size: number;
  sha256: string;
  createdAt: string;
  createdBy: string;
  retentionUntil: string;
  legalHold: boolean;
}

/** Document register (GED) of the current company: search, filters, versions, fingerprint and download. */
@Component({
  selector: 'erp-dms',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DataTable, PageHeader, MatCardModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule,
    FormsModule, TranslatePipe, DecimalPipe],
  template: `
    <erp-page-header [title]="'domain.dms' | translate" icon="folder_open" [subtitle]="'dms.hint' | translate" />
    <mat-card appearance="outlined"><mat-card-content class="filters">
      <mat-form-field appearance="outline"><mat-label>{{ 'dms.search' | translate }}</mat-label>
        <input matInput [(ngModel)]="query" (keyup.enter)="apply()" data-testid="dms-search" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'dms.object' | translate }}</mat-label>
        <input matInput [(ngModel)]="entityType" (keyup.enter)="apply()" placeholder="SalesDelivery"
               data-testid="dms-entity" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'dms.docType' | translate }}</mat-label>
        <input matInput [(ngModel)]="docType" (keyup.enter)="apply()" placeholder="POD" data-testid="dms-doctype" />
      </mat-form-field>
      <button mat-flat-button (click)="apply()" data-testid="dms-apply">{{ 'dms.apply' | translate }}</button>
    </mat-card-content></mat-card>
    <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="reload()" testId="dms-table"
                    (rowClick)="selected.set($event)" />
    @if (selected(); as d) {
      <mat-card appearance="outlined" class="detail" data-testid="dms-detail"><mat-card-content>
        <h2>{{ d.title }}</h2>
        <dl>
          <dt>{{ 'dms.object' | translate }}</dt><dd>{{ d.entityType }} · {{ d.entityId }}</dd>
          <dt>{{ 'dms.docType' | translate }}</dt><dd>{{ d.docType }}</dd>
          <dt>{{ 'dms.file' | translate }}</dt><dd>{{ d.filename }} ({{ d.contentType }}, {{ d.size | number }} o)</dd>
          <dt>{{ 'dms.version' | translate }}</dt><dd>v{{ d.currentVersion }}</dd>
          <dt>{{ 'dms.fingerprint' | translate }}</dt><dd class="mono">{{ d.sha256 }}</dd>
          <dt>{{ 'dms.deposited' | translate }}</dt><dd>{{ d.createdAt.substring(0, 16).replace('T', ' ') }} · {{ d.createdBy }}</dd>
          <dt>{{ 'dms.retention' | translate }}</dt>
          <dd>{{ d.retentionUntil }}@if (d.legalHold) { · {{ 'dms.legalHold' | translate }} }</dd>
        </dl>
        <button mat-stroked-button (click)="get(d)" data-testid="dms-download">
          <mat-icon>download</mat-icon>{{ 'dms.download' | translate }}
        </button>
      </mat-card-content></mat-card>
    }
  `,
  styles: `
    .filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: baseline; }
    mat-card { margin-bottom: 16px; }
    .detail { margin-top: 16px; }
    dl { display: grid; grid-template-columns: max-content 1fr; gap: 6px 16px; margin: 0 0 16px; }
    dt { font-weight: 500; }
    dd { margin: 0; }
    .mono { font-family: monospace; font-size: 12px; word-break: break-all; }
  `,
})
export class Dms {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected query = '';
  protected entityType = '';
  protected docType = '';
  private readonly filters = signal({ q: '', entityType: '', docType: '' });
  protected readonly selected = signal<DocumentRow | null>(null);
  protected readonly reload = computed(() => ({ ...this.filters(), company: this.company.current()?.id }));
  protected readonly columns: Column<DocumentRow>[] = [
    { key: 'createdAt', label: 'field.date', value: (d) => d.createdAt.substring(0, 16).replace('T', ' ') },
    { key: 'title', label: 'field.title', value: (d) => d.title },
    { key: 'docType', label: 'field.type', value: (d) => d.docType },
    { key: 'entity', label: 'dms.object', value: (d) => `${d.entityType} · ${d.entityId}` },
    { key: 'filename', label: 'dms.file', value: (d) => d.filename },
    { key: 'version', label: 'dms.version', value: (d) => `v${d.currentVersion}` },
    { key: 'createdBy', label: 'dms.depositedBy', value: (d) => d.createdBy },
  ];
  protected readonly fetch = (r: PageRequest) => {
    const companyId = this.company.current()?.id;
    if (!companyId) {
      return of<Page<DocumentRow>>({ content: [], page: 0, size: r.size, totalElements: 0, totalPages: 0 });
    }
    const f = this.filters();
    return this.api.get<Page<DocumentRow>>('platform/dms/register', {
      companyId, q: f.q, entityType: f.entityType, docType: f.docType, page: r.page, size: r.size,
    });
  };

  protected apply(): void {
    this.selected.set(null);
    this.filters.set({ q: this.query.trim(), entityType: this.entityType.trim(), docType: this.docType.trim() });
  }

  protected get(d: DocumentRow): void {
    this.api.blob(`platform/dms/documents/${d.id}/content`).subscribe({
      next: (b) => download(b, d.filename),
      error: (e) => this.notify.error(e),
    });
  }
}
