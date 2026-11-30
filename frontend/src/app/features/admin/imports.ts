import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { AdminNav } from './admin-nav';
import { download } from './audit';

interface ImportType {
  objectType: string;
  columns: { name: string; required: boolean; description: string }[];
}

interface Job {
  id: string;
  status: string;
  total: number;
  created: number;
  updated: number;
  unchanged: number;
  rejected: number;
}

interface Rejection {
  row: number;
  field: string | null;
  message: string;
}

/** Generic import (simulation, rejection report, idempotent reload) — also the migration tool. */
@Component({
  selector: 'erp-imports',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, MatFormFieldModule, MatSelectModule, MatCheckboxModule, MatButtonModule, FormsModule, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1>{{ 'admin.imports' | translate }}</h1>
    <mat-form-field appearance="outline">
      <mat-label>{{ 'admin.objectType' | translate }}</mat-label>
      <mat-select [(ngModel)]="type" data-testid="import-type">
        @for (t of types(); track t.objectType) { <mat-option [value]="t">{{ t.objectType }}</mat-option> }
      </mat-select>
    </mat-form-field>
    @if (type) {
      <p>{{ 'admin.columns' | translate }} :
        @for (c of type.columns; track c.name) { <code>{{ c.name }}{{ c.required ? '*' : '' }}</code> }</p>
      <button mat-stroked-button (click)="template()">{{ 'admin.template' | translate }}</button>
      <mat-checkbox [(ngModel)]="simulation" data-testid="import-simulation">{{ 'admin.simulation' | translate }}</mat-checkbox>
      <input type="file" accept=".csv,.xlsx" (change)="run($event)" data-testid="import-file" />
    }
    @if (job(); as j) {
      <p data-testid="import-result">{{ j.status }} — {{ 'admin.total' | translate }} {{ j.total }},
        {{ 'admin.created' | translate }} {{ j.created }}, {{ 'admin.updated' | translate }} {{ j.updated }},
        {{ 'admin.unchanged' | translate }} {{ j.unchanged }}, {{ 'admin.rejected' | translate }} {{ j.rejected }}</p>
      @for (r of rejections(); track r.row) {
        <p class="rej" data-testid="import-rejection">L{{ r.row }} {{ r.field ?? '' }} : {{ r.message }}</p>
      }
    }
  `,
  styles: `.rej { color: #b00020; margin: 2px 0; }`,
})
export class Imports {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly types = signal<ImportType[]>([]);
  protected readonly job = signal<Job | null>(null);
  protected readonly rejections = signal<Rejection[]>([]);
  protected type: ImportType | null = null;
  protected simulation = true;

  constructor() {
    this.api.get<ImportType[]>('platform/imports/types').subscribe({ next: (t) => this.types.set(t), error: () => undefined });
  }

  template(): void {
    if (this.type) {
      this.api.blob(`platform/imports/types/${this.type.objectType}/template`).subscribe((b) =>
        download(b, `${this.type?.objectType}-template.xlsx`));
    }
  }

  run(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file || !this.type) {
      return;
    }
    this.api.upload<Job>(`platform/imports/${this.type.objectType}`, file, {
      simulation: this.simulation, companyId: this.company.current()?.id,
    }).subscribe({
      next: (j) => {
        this.job.set(j);
        this.api.get<Rejection[]>(`platform/imports/jobs/${j.id}/rejections`).subscribe((r) => this.rejections.set(r));
      },
      error: (e) => this.notify.error(e),
    });
  }
}
