import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { AdminNav } from './admin-nav';

interface Entry {
  seq: number;
  occurredAt: string;
  actor: string;
  module: string;
  entityType: string;
  entityId: string;
  action: string;
  diff: string | null;
  reason: string | null;
}

/** Hash-chained audit log: search, integrity verification and controlled export (SCE-040, D09). */
@Component({
  selector: 'erp-audit',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, DataTable, MatFormFieldModule, MatInputModule, MatButtonModule, FormsModule, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1>{{ 'admin.audit' | translate }}</h1>
    <div class="filters">
      <mat-form-field appearance="outline"><mat-label>{{ 'field.entityType' | translate }}</mat-label>
        <input matInput [(ngModel)]="entityType" data-testid="audit-entity" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'field.actor' | translate }}</mat-label>
        <input matInput [(ngModel)]="actor" data-testid="audit-actor" /></mat-form-field>
      <button mat-flat-button (click)="reload.set(reload() + 1)" data-testid="audit-search">{{ 'common.search' | translate }}</button>
      <button mat-stroked-button (click)="verify()" data-testid="audit-verify">{{ 'admin.verifyChain' | translate }}</button>
      <button mat-stroked-button (click)="export()" data-testid="audit-export">{{ 'common.export' | translate }}</button>
    </div>
    @if (verification()) { <p data-testid="audit-verification">{{ verification() }}</p> }
    <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="reload()" testId="audit-table" />
  `,
  styles: `.filters { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }`,
})
export class Audit {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected entityType = '';
  protected actor = '';
  protected readonly reload = signal(0);
  protected readonly verification = signal<string | null>(null);
  protected readonly columns: Column<Entry>[] = [
    { key: 'seq', label: '#', value: (e) => e.seq },
    { key: 'occurredAt', label: 'field.date', value: (e) => e.occurredAt.substring(0, 19).replace('T', ' ') },
    { key: 'actor', label: 'field.actor', value: (e) => e.actor },
    { key: 'entity', label: 'field.entityType', value: (e) => `${e.module}/${e.entityType} ${e.entityId}` },
    { key: 'action', label: 'field.action', value: (e) => e.action },
    { key: 'diff', label: 'field.changes', value: (e) => e.diff ?? '' },
    { key: 'reason', label: 'field.reason', value: (e) => e.reason ?? '' },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Entry>>('platform/audit', { entityType: this.entityType, actor: this.actor, page: r.page, size: r.size });

  verify(): void {
    this.api.post<{ valid: boolean; entries: number; message: string }>('platform/audit/verify').subscribe({
      next: (r) => this.verification.set(`${r.valid ? '✓' : '✗'} ${r.message} (${r.entries})`),
      error: (e) => this.notify.error(e),
    });
  }

  export(): void {
    this.api.blob('platform/audit/export', { entityType: this.entityType, actor: this.actor }).subscribe({
      next: (b) => download(b, 'audit-log.csv'),
      error: (e) => this.notify.error(e),
    });
  }
}

export function download(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}
