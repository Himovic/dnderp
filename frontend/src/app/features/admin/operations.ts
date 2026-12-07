import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { AdminNav } from './admin-nav';
import { download } from './audit';

interface Backup {
  id: string;
  number: string;
  kind: string;
  target: string;
  endedAt: string;
  status: string;
  sizeBytes: number;
  encrypted: boolean;
  verification: string | null;
}

interface BackupStatus {
  status: string;
  ageHours?: number;
  rpoHours?: number;
}

interface Exercise {
  id: string;
  number: string;
  scenario: string;
  backupNumber: string;
  rtoMinutes: number;
  rtoTarget: number;
  rpoMinutes: number;
  rpoTarget: number;
  auditChainOk: boolean;
  withinTargets: boolean;
  status: string;
  performedBy: string;
  validatedBy: string | null;
}

interface Deployment {
  environment: string;
  appVersion: string;
  gitCommit: string | null;
  migrations: string;
  startedAt: string;
}

interface ReversibilityExport {
  id: string;
  number: string;
  companyCode: string;
  reason: string;
  status: string;
  requestedBy: string;
  validatedBy: string | null;
  tables: number | null;
  rows: number | null;
  downloads: number;
}

/** Backups and RPO, recovery exercises, deployment journal and reversibility exports (EXT-0421..0441). */
@Component({
  selector: 'erp-admin-operations',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, DataTable, MatFormFieldModule, MatInputModule, MatButtonModule, FormsModule, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1>{{ 'admin.operations' | translate }}</h1>
    <h2>{{ 'ops.backups' | translate }}</h2>
    @if (status(); as s) {
      <p data-testid="backup-status" [class.alert]="s.status !== 'OK'">
        {{ 'ops.backupStatus.' + s.status | translate }}
        @if (s.ageHours !== undefined) { — {{ 'ops.lastRestorePoint' | translate }} {{ s.ageHours }} h / RPO {{ s.rpoHours }} h }
      </p>
    }
    <erp-data-table [columns]="backupColumns" [fetch]="fetchBackups" [reloadKey]="reload()" testId="backup-table" />

    <h2>{{ 'ops.exercises' | translate }}</h2>
    <erp-data-table [columns]="exerciseColumns" [fetch]="fetchExercises" [reloadKey]="reload()" testId="dr-table"
                    (rowClick)="exercise.set($event)" />
    @if (exercise(); as x) {
      <div class="form" data-testid="dr-selected">
        <span>{{ x.number }} — {{ x.scenario }}</span>
        @if (x.status === 'RECORDED') {
          <mat-form-field appearance="outline" class="wide"><mat-label>{{ 'sec.comment' | translate }}</mat-label>
            <input matInput [(ngModel)]="comment" data-testid="dr-comment" /></mat-form-field>
          <button mat-flat-button (click)="decide(x, 'validate')" data-testid="dr-validate">{{ 'sec.approve' | translate }}</button>
          <button mat-stroked-button (click)="decide(x, 'reject')" data-testid="dr-reject">{{ 'sec.reject' | translate }}</button>
        }
      </div>
    }

    <h2>{{ 'ops.deployments' | translate }}</h2>
    <erp-data-table [columns]="deploymentColumns" [fetch]="fetchDeployments" [reloadKey]="reload()" testId="deploy-table" />

    <h2>{{ 'ops.reversibility' | translate }}</h2>
    <div class="form">
      <mat-form-field appearance="outline" class="wide"><mat-label>{{ 'field.reason' | translate }}</mat-label>
        <input matInput [(ngModel)]="reason" data-testid="rev-reason" /></mat-form-field>
      <button mat-flat-button (click)="requestExport()" data-testid="rev-request">{{ 'ops.requestExport' | translate }}</button>
    </div>
    <erp-data-table [columns]="exportColumns" [fetch]="fetchExports" [reloadKey]="reload()" testId="rev-table"
                    (rowClick)="exportRow.set($event)" />
    @if (exportRow(); as e) {
      <div class="form" data-testid="rev-selected">
        <span>{{ e.number }} — {{ e.companyCode }} : {{ 'sec.status.' + e.status | translate }}</span>
        @if (e.status === 'REQUESTED') {
          <button mat-flat-button (click)="produce(e)" data-testid="rev-validate">{{ 'ops.produce' | translate }}</button>
        }
        @if (e.status === 'PRODUCED') {
          <button mat-stroked-button (click)="downloadExport(e)" data-testid="rev-download">{{ 'ops.download' | translate }}</button>
        }
      </div>
    }
  `,
  styles: `.form { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; } .wide { min-width: 320px; }
    .alert { color: var(--mat-sys-error); font-weight: 600; }`,
})
export class Operations {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected comment = '';
  protected reason = '';
  protected readonly reload = signal(0);
  protected readonly status = signal<BackupStatus | null>(null);
  protected readonly exercise = signal<Exercise | null>(null);
  protected readonly exportRow = signal<ReversibilityExport | null>(null);
  protected readonly backupColumns: Column<Backup>[] = [
    { key: 'number', label: 'ops.number', value: (b) => b.number },
    { key: 'endedAt', label: 'field.date', value: (b) => b.endedAt.substring(0, 16).replace('T', ' ') },
    { key: 'kind', label: 'field.type', value: (b) => b.kind },
    { key: 'status', label: 'field.status', value: (b) => b.status },
    { key: 'encrypted', label: 'ops.encrypted', value: (b) => (b.encrypted ? '✓' : '✗') },
    { key: 'verification', label: 'ops.verification', value: (b) => b.verification ?? '' },
    { key: 'size', label: 'ops.size', value: (b) => `${Math.round(b.sizeBytes / 1024)} Kio` },
  ];
  protected readonly exerciseColumns: Column<Exercise>[] = [
    { key: 'number', label: 'ops.number', value: (x) => x.number },
    { key: 'scenario', label: 'ops.scenario', value: (x) => x.scenario },
    { key: 'rto', label: 'RTO', value: (x) => `${x.rtoMinutes} / ${x.rtoTarget} min` },
    { key: 'rpo', label: 'RPO', value: (x) => `${x.rpoMinutes} / ${x.rpoTarget} min` },
    { key: 'chain', label: 'ops.auditChain', value: (x) => (x.auditChainOk ? '✓' : '✗') },
    { key: 'targets', label: 'ops.withinTargets', value: (x) => (x.withinTargets ? '✓' : '✗') },
    { key: 'status', label: 'field.status', value: (x) => x.status },
    { key: 'validatedBy', label: 'sec.decidedBy', value: (x) => x.validatedBy ?? '' },
  ];
  protected readonly deploymentColumns: Column<Deployment>[] = [
    { key: 'startedAt', label: 'field.date', value: (d) => d.startedAt.substring(0, 16).replace('T', ' ') },
    { key: 'environment', label: 'ops.environment', value: (d) => d.environment },
    { key: 'appVersion', label: 'ops.version', value: (d) => d.appVersion },
    { key: 'gitCommit', label: 'ops.commit', value: (d) => d.gitCommit ?? '' },
    { key: 'migrations', label: 'ops.migrations', value: (d) => d.migrations },
  ];
  protected readonly exportColumns: Column<ReversibilityExport>[] = [
    { key: 'number', label: 'ops.number', value: (e) => e.number },
    { key: 'companyCode', label: 'ops.company', value: (e) => e.companyCode },
    { key: 'status', label: 'field.status', value: (e) => e.status },
    { key: 'tables', label: 'ops.tables', value: (e) => e.tables ?? '' },
    { key: 'rows', label: 'ops.rows', value: (e) => e.rows ?? '' },
    { key: 'downloads', label: 'ops.downloads', value: (e) => e.downloads },
    { key: 'requestedBy', label: 'sec.requestedBy', value: (e) => e.requestedBy },
    { key: 'validatedBy', label: 'sec.decidedBy', value: (e) => e.validatedBy ?? '' },
  ];
  protected readonly fetchBackups = (r: PageRequest) =>
    this.api.get<Page<Backup>>('platform/operations/backups', { page: r.page, size: r.size });
  protected readonly fetchExercises = (r: PageRequest) =>
    this.api.get<Page<Exercise>>('platform/operations/dr-exercises', { page: r.page, size: r.size });
  protected readonly fetchDeployments = (r: PageRequest) =>
    this.api.get<Page<Deployment>>('platform/operations/deployments', { page: r.page, size: r.size });
  protected readonly fetchExports = (r: PageRequest) =>
    this.api.get<Page<ReversibilityExport>>('platform/reversibility-exports', { page: r.page, size: r.size });

  constructor() {
    this.api.get<BackupStatus>('platform/operations/backups/status').subscribe({
      next: (s) => this.status.set(s),
      error: () => this.status.set(null),
    });
  }

  decide(x: Exercise, action: 'validate' | 'reject'): void {
    this.api.post<Exercise>(`platform/operations/dr-exercises/${x.id}/${action}`, { comment: this.comment }).subscribe({
      next: (d) => { this.exercise.set(d); this.reload.set(this.reload() + 1); },
      error: (e) => this.notify.error(e),
    });
  }

  requestExport(): void {
    const company = this.company.current();
    this.api.post<ReversibilityExport>('platform/reversibility-exports', { companyId: company?.id, reason: this.reason })
      .subscribe({
        next: (e) => { this.exportRow.set(e); this.reload.set(this.reload() + 1); this.notify.ok('sec.requested'); },
        error: (e) => this.notify.error(e),
      });
  }

  produce(e: ReversibilityExport): void {
    this.api.post<ReversibilityExport>(`platform/reversibility-exports/${e.id}/validate`).subscribe({
      next: (d) => { this.exportRow.set(d); this.reload.set(this.reload() + 1); },
      error: (err) => this.notify.error(err),
    });
  }

  downloadExport(e: ReversibilityExport): void {
    this.api.blob(`platform/reversibility-exports/${e.id}/download`).subscribe({
      next: (b) => { download(b, `${e.number}.zip`); this.reload.set(this.reload() + 1); },
      error: (err) => this.notify.error(err),
    });
  }
}
