import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { INT_STYLES, INT_TABS, Row, at } from './integration.routes';

/**
 * API clients of the external systems: a technical role (never an administration role), a validity, a rate limit; the
 * key is shown once, activated by another user, rotated or revoked; every call is logged.
 */
@Component({
  selector: 'erp-int-api-clients',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, StatusChip, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="integration" prefix="int" [tabs]="tabs" />
    <erp-page-header [title]="'int.apiClients' | translate" icon="key" [subtitle]="'int.apiClientsHint' | translate">
      <button mat-flat-button (click)="creating.set(true)" data-testid="int-new-client"><mat-icon>add</mat-icon>{{ 'int.newClient' | translate }}</button>
    </erp-page-header>
    @if (creating()) {
      <div class="form erp-card" data-testid="int-client-form">
        <label>{{ 'int.clientId' | translate }}<input [value]="clientId()" (input)="clientId.set($any($event.target).value)" placeholder="wms-partner" data-testid="int-c-id" /></label>
        <label>{{ 'int.name' | translate }}<input [value]="name()" (input)="name.set($any($event.target).value)" data-testid="int-c-name" /></label>
        <label>{{ 'int.role' | translate }}<input [value]="role()" (input)="role.set($any($event.target).value)" placeholder="AUDITOR" data-testid="int-c-role" /></label>
        <label>{{ 'int.companyScope' | translate }}
          <select (change)="scoped.set($any($event.target).value === 'yes')" data-testid="int-c-company">
            <option value="no">{{ 'int.allCompanies' | translate }}</option>
            @if (company.current(); as c) { <option value="yes">{{ c.code }}</option> }
          </select>
        </label>
        <label>{{ 'int.validityDays' | translate }}<input type="number" min="1" [value]="validity()" (input)="validity.set(+$any($event.target).value)" data-testid="int-c-validity" /></label>
        <label>{{ 'int.rateLimit' | translate }}<input type="number" min="1" [value]="rate()" (input)="rate.set(+$any($event.target).value)" data-testid="int-c-rate" /></label>
        <div class="actions">
          <button mat-flat-button (click)="create()" data-testid="int-c-save"><mat-icon>save</mat-icon>{{ 'common.save' | translate }}</button>
          <button mat-button (click)="creating.set(false)">{{ 'common.cancel' | translate }}</button>
        </div>
      </div>
    }
    @if (key(); as k) {
      <div class="row erp-card" data-testid="int-key-panel">
        <mat-icon>warning</mat-icon><strong>{{ 'int.keyOnce' | translate }}</strong>
        <code class="key grow" data-testid="int-api-key">{{ k }}</code>
        <button mat-stroked-button (click)="copy(k)"><mat-icon>content_copy</mat-icon>{{ 'int.copy' | translate }}</button>
        <button mat-button (click)="key.set(null)">{{ 'common.close' | translate }}</button>
      </div>
    }
    @if (selected(); as c) {
      <div class="row erp-card" data-testid="int-client-panel">
        <strong>{{ c['client_id'] }}</strong> — {{ c['name'] }}
        <erp-status [status]="c['status']" [label]="'int.clientStatus.' + c['status'] | translate" />
        <span class="muted">{{ c['role_code'] }} · {{ c['key_prefix'] }}… · {{ 'int.expiresAt' | translate }} {{ time(c['expires_at']).substring(0, 10) }}
          · {{ c['rate_limit_per_minute'] }}/min · {{ 'int.createdBy' | translate }} {{ c['created_by'] }}
          @if (c['approved_by']) { · {{ 'int.approvedBy' | translate }} {{ c['approved_by'] }} }</span>
        @if (c['status'] === 'PENDING') {
          <button mat-flat-button (click)="act(c, 'approve')" data-testid="int-c-approve"><mat-icon>verified</mat-icon>{{ 'int.approve' | translate }}</button>
        }
        @if (c['status'] !== 'REVOKED') {
          <button mat-stroked-button (click)="act(c, 'rotate')" data-testid="int-c-rotate"><mat-icon>autorenew</mat-icon>{{ 'int.rotate' | translate }}</button>
          <input class="grow" [placeholder]="'int.reason' | translate" [value]="reason()" (input)="reason.set($any($event.target).value)" data-testid="int-c-reason" />
          <button mat-stroked-button (click)="act(c, 'revoke')" data-testid="int-c-revoke"><mat-icon>block</mat-icon>{{ 'int.revoke' | translate }}</button>
        }
      </div>
      <h3>{{ 'int.callLog' | translate }}</h3>
      <erp-data-table [columns]="callColumns" [fetch]="calls" [reloadKey]="c['id'] + '-' + reload()" testId="int-calls" />
    }
    <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="reload()" testId="int-clients" (rowClick)="select($event)" />
  `,
  styles: INT_STYLES,
})
export class ApiClients {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = INT_TABS;
  protected readonly creating = signal(false);
  protected readonly clientId = signal('');
  protected readonly name = signal('');
  protected readonly role = signal('');
  protected readonly scoped = signal(false);
  protected readonly validity = signal(365);
  protected readonly rate = signal(60);
  protected readonly key = signal<string | null>(null);
  protected readonly selected = signal<Row | null>(null);
  protected readonly reason = signal('');
  protected readonly reload = signal(0);
  protected readonly time = at;
  protected readonly selectedId = computed(() => this.selected()?.['id']);
  protected readonly columns: Column<Row>[] = [
    { key: 'client', label: 'int.clientId', value: (r) => r['client_id'] as string },
    { key: 'name', label: 'int.name', value: (r) => r['name'] as string },
    { key: 'role', label: 'int.role', value: (r) => r['role_code'] as string },
    { key: 'prefix', label: 'int.keyPrefix', value: (r) => `${r['key_prefix']}…` },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('int.clientStatus.' + r['status']), status: (r) => String(r['status']) },
    { key: 'expires', label: 'int.expiresAt', value: (r) => at(r['expires_at']).substring(0, 10) },
    { key: 'rate', label: 'int.rateLimit', value: (r) => `${r['rate_limit_per_minute']}/min` },
    { key: 'last', label: 'int.lastUsed', value: (r) => at(r['last_used_at']) },
  ];
  protected readonly callColumns: Column<Row>[] = [
    { key: 'at', label: 'int.at', value: (r) => at(r['at'], true) },
    { key: 'method', label: 'int.method', value: (r) => r['method'] as string },
    { key: 'path', label: 'int.path', value: (r) => r['path'] as string },
    { key: 'status', label: 'int.httpStatus', value: (r) => String(r['status']) },
    { key: 'duration', label: 'int.durationMs', value: (r) => String(r['duration_ms']) },
  ];
  protected readonly fetch = (r: PageRequest) => this.api.get<Page<Row>>('integration/api-clients', { page: r.page, size: r.size });
  protected readonly calls = (r: PageRequest) =>
    this.api.get<Page<Row>>(`integration/api-clients/${this.selectedId()}/calls`, { page: r.page, size: r.size });

  select(r: Row): void {
    this.selected.set(r);
    this.reason.set('');
  }

  create(): void {
    this.api.post<Row>('integration/api-clients', {
      clientId: this.clientId().trim(), name: this.name().trim(), roleCode: this.role().trim(),
      companyId: this.scoped() ? this.company.current()?.id : null, validityDays: this.validity(), rateLimitPerMinute: this.rate(),
    }).subscribe({
      next: (c) => {
        this.key.set(c['apiKey'] as string);
        this.creating.set(false);
        this.selected.set(c);
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }

  act(c: Row, action: 'approve' | 'rotate' | 'revoke'): void {
    const body = action === 'revoke' ? { reason: this.reason() } : {};
    this.api.post<Row>(`integration/api-clients/${c['id']}/${action}`, body).subscribe({
      next: (r) => {
        if (r['apiKey']) {
          this.key.set(r['apiKey'] as string);
        }
        this.notify.ok('int.client.' + action);
        this.selected.set(r);
        this.reason.set('');
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }

  copy(k: string): void {
    navigator.clipboard?.writeText(k).then(() => this.notify.ok('int.copied'), () => undefined);
  }
}
