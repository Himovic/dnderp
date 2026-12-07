import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { LanguageService } from '../../core/i18n/language.service';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { BI_STYLES, BI_TABS, Row, formatValue, label } from './bi.routes';

interface Draft {
  warnThreshold: string;
  alertThreshold: string;
  target: string;
  ownerRole: string;
  active: boolean;
  confidential: boolean;
}

/**
 * KPI settings by company (thresholds, target, owner role, active, confidential): every change is a request applied
 * only once validated by another user (SoD BI_KPI_CHANGE).
 */
@Component({
  selector: 'erp-bi-settings',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="bi" prefix="bi" [tabs]="tabs" />
    <erp-page-header [title]="'bi.settings' | translate" icon="tune" [subtitle]="'bi.settingsHint' | translate" />
    @if (editing(); as code) {
      <div class="row erp-card" data-testid="bi-change-form">
        <strong>{{ code }}</strong>
        <label>{{ 'bi.warn' | translate }} <input type="number" [value]="draft().warnThreshold" (input)="patch('warnThreshold', $any($event.target).value)" data-testid="bi-warn" /></label>
        <label>{{ 'bi.alert' | translate }} <input type="number" [value]="draft().alertThreshold" (input)="patch('alertThreshold', $any($event.target).value)" data-testid="bi-alert" /></label>
        <label>{{ 'bi.target' | translate }} <input type="number" [value]="draft().target" (input)="patch('target', $any($event.target).value)" data-testid="bi-target" /></label>
        <label>{{ 'bi.owner' | translate }} <input [value]="draft().ownerRole" (input)="patch('ownerRole', $any($event.target).value)" data-testid="bi-owner" /></label>
        <label><input type="checkbox" [checked]="draft().active" (change)="patch('active', $any($event.target).checked)" /> {{ 'bi.active' | translate }}</label>
        <label><input type="checkbox" [checked]="draft().confidential" (change)="patch('confidential', $any($event.target).checked)" /> {{ 'bi.confidential' | translate }}</label>
        <input class="grow" [placeholder]="'bi.reason' | translate" [value]="reason()" (input)="reason.set($any($event.target).value)" data-testid="bi-reason" />
        <button mat-flat-button (click)="request(code)" data-testid="bi-request"><mat-icon>send</mat-icon>{{ 'bi.requestChange' | translate }}</button>
        <button mat-button (click)="editing.set(null)">{{ 'common.close' | translate }}</button>
      </div>
    }
    <div class="erp-card scroll">
      <table class="lines" data-testid="bi-kpis">
        <thead><tr>
          <th>{{ 'field.code' | translate }}</th><th>{{ 'bi.kpi' | translate }}</th><th>{{ 'bi.domain' | translate }}</th>
          <th>{{ 'bi.warn' | translate }}</th><th>{{ 'bi.alert' | translate }}</th><th>{{ 'bi.target' | translate }}</th>
          <th>{{ 'bi.owner' | translate }}</th><th>{{ 'bi.active' | translate }}</th><th>{{ 'bi.confidential' | translate }}</th><th></th>
        </tr></thead>
        <tbody>
          @for (k of kpis(); track k['code']) {
            <tr [attr.data-testid]="'bi-kpi-' + k['code']">
              <td>{{ k['code'] }}</td><td>{{ name(k) }}</td><td>{{ k['domain'] }}</td>
              <td>{{ format(k['warn_threshold'], k['unit']) }}</td><td>{{ format(k['alert_threshold'], k['unit']) }}</td>
              <td>{{ format(k['target'], k['unit']) }}</td><td>{{ k['owner_role'] ?? '' }}</td>
              <td>{{ k['active'] ? '✔' : '' }}</td><td>{{ k['confidential'] ? '✔' : '' }}</td>
              <td><button mat-icon-button (click)="edit(k)" [attr.data-testid]="'bi-edit-' + k['code']"><mat-icon>edit</mat-icon></button></td>
            </tr>
          }
        </tbody>
      </table>
    </div>
    <h2>{{ 'bi.changes' | translate }}</h2>
    @if (decision(); as c) {
      <div class="row erp-card" data-testid="bi-decision">
        <strong>{{ c['kpi_code'] }}</strong> <span>{{ c['before_value'] }} → {{ c['after_value'] }}</span>
        <em>{{ c['reason'] }} ({{ c['requested_by'] }})</em>
        <input class="grow" [placeholder]="'bi.comment' | translate" [value]="comment()" (input)="comment.set($any($event.target).value)" data-testid="bi-decision-comment" />
        <button mat-flat-button (click)="decide(c, true)" data-testid="bi-approve"><mat-icon>check</mat-icon>{{ 'bi.approve' | translate }}</button>
        <button mat-stroked-button (click)="decide(c, false)" data-testid="bi-reject"><mat-icon>close</mat-icon>{{ 'bi.reject' | translate }}</button>
      </div>
    }
    @if (company.current()) {
      <erp-data-table [columns]="changeColumns" [fetch]="fetchChanges" [reloadKey]="key()" testId="bi-changes" (rowClick)="pick($event)" />
    }
  `,
  styles: `${BI_STYLES} .scroll { overflow-x: auto; padding: 8px 12px; margin-bottom: 16px; }`,
})
export class BiSettings {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  private readonly lang = inject(LanguageService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = BI_TABS;
  protected readonly kpis = signal<Row[]>([]);
  protected readonly editing = signal<string | null>(null);
  protected readonly draft = signal<Draft>({ warnThreshold: '', alertThreshold: '', target: '', ownerRole: '', active: true, confidential: false });
  protected readonly reason = signal('');
  protected readonly decision = signal<Row | null>(null);
  protected readonly comment = signal('');
  protected readonly reload = signal(0);
  protected readonly format = formatValue;
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.reload()}`);
  protected readonly changeColumns: Column<Row>[] = [
    { key: 'at', label: 'bi.requestedAt', value: (r) => String(r['requested_at'] ?? '').substring(0, 16).replace('T', ' ') },
    { key: 'kpi', label: 'bi.kpi', value: (r) => r['kpi_code'] as string },
    { key: 'after', label: 'bi.newSettings', value: (r) => r['after_value'] as string },
    { key: 'reason', label: 'bi.reason', value: (r) => r['reason'] as string },
    { key: 'by', label: 'bi.requestedBy', value: (r) => r['requested_by'] as string },
    { key: 'decided', label: 'bi.decidedBy', value: (r) => (r['decided_by'] as string) ?? '' },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('bi.changeStatus.' + r['status']), status: (r) => String(r['status']) },
  ];
  protected readonly fetchChanges = (r: PageRequest) =>
    this.api.get<Page<Row>>(`bi/companies/${this.company.current()?.id}/changes`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      this.reload();
      if (c) {
        untracked(() => this.api.get<Row[]>(`bi/companies/${c.id}/kpis`).subscribe({
          next: (k) => this.kpis.set(k),
          error: (e) => this.notify.error(e),
        }));
      }
    });
  }

  name(r: Row): string {
    return label(r, this.lang.current());
  }

  private static str(v: unknown): string {
    return v === null || v === undefined ? '' : String(Number(v));
  }

  edit(k: Row): void {
    this.editing.set(String(k['code']));
    this.reason.set('');
    this.draft.set({
      warnThreshold: BiSettings.str(k['warn_threshold']),
      alertThreshold: BiSettings.str(k['alert_threshold']),
      target: BiSettings.str(k['target']),
      ownerRole: (k['owner_role'] as string) ?? '',
      active: k['active'] === true,
      confidential: k['confidential'] === true,
    });
  }

  patch<K extends keyof Draft>(key: K, value: Draft[K]): void {
    this.draft.update((d) => ({ ...d, [key]: value }));
  }

  request(code: string): void {
    const d = this.draft();
    const num = (v: string) => (v === '' ? null : Number(v));
    const settings = { warnThreshold: num(d.warnThreshold), alertThreshold: num(d.alertThreshold), target: num(d.target),
      active: d.active, confidential: d.confidential, ownerRole: d.ownerRole || null };
    this.api.post<Row>(`bi/companies/${this.company.current()?.id}/kpis/${code}/changes`, { settings, reason: this.reason() }).subscribe({
      next: () => {
        this.notify.ok('bi.changeRequested');
        this.editing.set(null);
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }

  pick(c: Row): void {
    this.decision.set(c['status'] === 'PENDING' ? c : null);
    this.comment.set('');
  }

  decide(c: Row, approve: boolean): void {
    this.api.post<Row>(`bi/changes/${c['id']}/decision`, { approve, comment: this.comment() }).subscribe({
      next: () => {
        this.notify.ok(approve ? 'bi.approved' : 'bi.rejected');
        this.decision.set(null);
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }
}
