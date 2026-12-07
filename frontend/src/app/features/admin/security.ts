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

interface AccessRequest {
  id: string;
  username: string;
  roleCode: string;
  validFrom: string;
  validTo: string;
  reason: string;
  status: string;
  requestedBy: string;
  decidedBy: string | null;
}

interface LoginEvent {
  username: string;
  eventType: string;
  occurredAt: string;
  amr: string | null;
  mfa: boolean;
  clientId: string | null;
  ipAddress: string | null;
}

/** Dated access requests validated by another user (SCE-040) and login history with MFA (EXT-0408). */
@Component({
  selector: 'erp-admin-security',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, DataTable, MatFormFieldModule, MatInputModule, MatButtonModule, FormsModule, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1>{{ 'admin.security' | translate }}</h1>
    <h2>{{ 'sec.accessRequests' | translate }}</h2>
    <div class="form">
      <mat-form-field appearance="outline"><mat-label>{{ 'field.username' | translate }}</mat-label>
        <input matInput [(ngModel)]="username" data-testid="ar-username" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'sec.role' | translate }}</mat-label>
        <input matInput [(ngModel)]="roleCode" data-testid="ar-role" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'field.validTo' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="validTo" data-testid="ar-valid-to" /></mat-form-field>
      <mat-form-field appearance="outline" class="wide"><mat-label>{{ 'field.reason' | translate }}</mat-label>
        <input matInput [(ngModel)]="reason" data-testid="ar-reason" /></mat-form-field>
      <button mat-flat-button (click)="request()" data-testid="ar-request">{{ 'sec.request' | translate }}</button>
    </div>
    <erp-data-table [columns]="requestColumns" [fetch]="fetchRequests" [reloadKey]="reload()" testId="ar-table"
                    (rowClick)="selected.set($event)" />
    @if (selected(); as r) {
      <div class="form" data-testid="ar-selected">
        <span>{{ r.username }} — {{ r.roleCode }} ({{ r.validFrom }} → {{ r.validTo }}) : {{ 'sec.status.' + r.status | translate }}</span>
        @if (r.status === 'PENDING') {
          <mat-form-field appearance="outline" class="wide"><mat-label>{{ 'sec.comment' | translate }}</mat-label>
            <input matInput [(ngModel)]="comment" data-testid="ar-comment" /></mat-form-field>
          <button mat-flat-button (click)="decide(r, 'approve')" data-testid="ar-approve">{{ 'sec.approve' | translate }}</button>
          <button mat-stroked-button (click)="decide(r, 'reject')" data-testid="ar-reject">{{ 'sec.reject' | translate }}</button>
        }
      </div>
    }
    <h2>{{ 'sec.logins' | translate }}</h2>
    <erp-data-table [columns]="loginColumns" [fetch]="fetchLogins" [reloadKey]="reload()" testId="login-table" />
  `,
  styles: `.form { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; } .wide { min-width: 320px; }`,
})
export class Security {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected username = '';
  protected roleCode = '';
  protected validTo = '';
  protected reason = '';
  protected comment = '';
  protected readonly reload = signal(0);
  protected readonly selected = signal<AccessRequest | null>(null);
  protected readonly requestColumns: Column<AccessRequest>[] = [
    { key: 'username', label: 'field.username', value: (r) => r.username },
    { key: 'roleCode', label: 'sec.role', value: (r) => r.roleCode },
    { key: 'validTo', label: 'field.validTo', value: (r) => r.validTo },
    { key: 'reason', label: 'field.reason', value: (r) => r.reason },
    { key: 'status', label: 'field.status', value: (r) => r.status },
    { key: 'requestedBy', label: 'sec.requestedBy', value: (r) => r.requestedBy },
    { key: 'decidedBy', label: 'sec.decidedBy', value: (r) => r.decidedBy ?? '' },
  ];
  protected readonly loginColumns: Column<LoginEvent>[] = [
    { key: 'occurredAt', label: 'field.date', value: (e) => e.occurredAt.substring(0, 19).replace('T', ' ') },
    { key: 'username', label: 'field.username', value: (e) => e.username },
    { key: 'eventType', label: 'field.type', value: (e) => e.eventType },
    { key: 'mfa', label: 'sec.mfa', value: (e) => (e.mfa ? '✓' : '—') },
    { key: 'amr', label: 'sec.methods', value: (e) => e.amr ?? '' },
    { key: 'clientId', label: 'sec.client', value: (e) => e.clientId ?? '' },
    { key: 'ipAddress', label: 'sec.ip', value: (e) => e.ipAddress ?? '' },
  ];
  protected readonly fetchRequests = (r: PageRequest) =>
    this.api.get<Page<AccessRequest>>('platform/access-requests', { page: r.page, size: r.size });
  protected readonly fetchLogins = (r: PageRequest) =>
    this.api.get<Page<LoginEvent>>('platform/security/logins', { page: r.page, size: r.size });

  request(): void {
    this.api.post<AccessRequest>('platform/access-requests', {
      username: this.username, roleCode: this.roleCode, scopeType: 'GLOBAL', scopeValue: '*',
      validTo: this.validTo || null, reason: this.reason,
    }).subscribe({
      next: (r) => { this.selected.set(r); this.reload.set(this.reload() + 1); this.notify.ok('sec.requested'); },
      error: (e) => this.notify.error(e),
    });
  }

  decide(r: AccessRequest, action: 'approve' | 'reject'): void {
    this.api.post<AccessRequest>(`platform/access-requests/${r.id}/${action}`, { comment: this.comment }).subscribe({
      next: (d) => { this.selected.set(d); this.reload.set(this.reload() + 1); },
      error: (e) => this.notify.error(e),
    });
  }
}
