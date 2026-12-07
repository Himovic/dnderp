import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { LanguageService } from '../../core/i18n/language.service';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { BI_STYLES, BI_TABS, Row, formatValue, label, monthStart, polyline, tone, dots } from './bi.routes';

/**
 * Dashboards by domain (DG, finance, sales, purchasing, stock, production, quality, maintenance, HR, IT): one card per
 * KPI with the month's value, its threshold level, the 12-month trend and the open alert; a card opens the drill-down.
 */
@Component({
  selector: 'erp-bi-dashboards',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, RouterLink, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="bi" prefix="bi" [tabs]="tabs" />
    <erp-page-header [title]="'bi.dashboards' | translate" icon="insights" [subtitle]="'bi.dashboardsHint' | translate">
      <button mat-stroked-button (click)="compute()" data-testid="bi-compute"><mat-icon>refresh</mat-icon>{{ 'bi.compute' | translate }}</button>
      <button mat-stroked-button (click)="freeze()" data-testid="bi-freeze"><mat-icon>lock</mat-icon>{{ 'bi.freeze' | translate }}</button>
    </erp-page-header>
    <nav class="chips" data-testid="bi-dashboard-list">
      @for (d of list(); track d['code']) {
        <a class="chip" [class.active]="d['code'] === selected()" [routerLink]="['/bi/dashboards', d['code']]"
          [attr.data-testid]="'bi-dash-' + d['code']">
          <mat-icon>{{ d['icon'] || 'insights' }}</mat-icon>{{ name(d) }}
        </a>
      }
    </nav>
    <div class="row erp-card">
      <label>{{ 'bi.month' | translate }} <input type="month" [value]="month().substring(0, 7)" (change)="setMonth($any($event.target).value)" data-testid="bi-month" /></label>
      @if (board()?.['period']) { <span class="period">{{ board()?.['period'] }}</span> }
    </div>
    @if (board(); as b) {
      <div class="cards" data-testid="bi-cards">
        @for (c of cards(); track c['code']) {
          <a class="card erp-card" [class]="'card erp-card ' + tone(c['level'])" [routerLink]="c['masked'] ? null : ['/bi/kpi', c['code']]"
            [queryParams]="{ dimension: c['default_dimension'] ?? null, month: month() }" [attr.data-testid]="'bi-card-' + c['code']">
            <div class="head">
              <span class="title">{{ name(c) }}</span>
              @if (c['alert']) {
                <mat-icon class="alert" [attr.data-testid]="'bi-card-alert-' + c['code']">notifications_active</mat-icon>
              }
              @if (c['frozen']) { <mat-icon class="lock">lock</mat-icon> }
            </div>
            @if (c['masked']) {
              <span class="value masked" data-testid="bi-card-masked"><mat-icon>visibility_off</mat-icon>{{ 'bi.confidential' | translate }}</span>
            } @else {
              <span class="value" [attr.data-testid]="'bi-value-' + c['code']">{{ format(c['value'], c['unit']) }}</span>
              <svg class="spark" viewBox="0 0 160 36" preserveAspectRatio="none" aria-hidden="true">
                <polyline [attr.points]="spark(c)" fill="none" stroke="currentColor" stroke-width="2" />
                @for (p of dotsOf(spark(c)); track $index) { <circle [attr.cx]="p[0]" [attr.cy]="p[1]" r="2.5" fill="currentColor" /> }
              </svg>
              <span class="foot">
                <span [class]="'level lvl-' + tone(c['level'])" [attr.data-testid]="'bi-level-' + c['code']">{{ 'bi.level.' + (c['level'] ?? 'NONE') | translate }}</span>
                @if (c['warn_threshold'] !== null) { <span>{{ 'bi.warn' | translate }} {{ format(c['warn_threshold'], c['unit']) }}</span> }
                @if (c['alert_threshold'] !== null) { <span>{{ 'bi.alert' | translate }} {{ format(c['alert_threshold'], c['unit']) }}</span> }
              </span>
            }
          </a>
        } @empty {
          <p class="empty">{{ 'bi.noKpi' | translate }}</p>
        }
      </div>
    }
  `,
  styles: `${BI_STYLES}
    .chips { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 16px; }
    .chip { display: inline-flex; align-items: center; gap: 6px; padding: 6px 14px; border-radius: 999px; text-decoration: none;
      color: inherit; border: 1px solid var(--mat-sys-outline-variant); font-size: 14px; }
    .chip mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .chip.active { background: var(--mat-sys-primary-container); color: var(--mat-sys-on-primary-container); border-color: transparent; }
    .period { opacity: .7; }
    .cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 16px; }
    .card { display: flex; flex-direction: column; gap: 6px; padding: 16px 18px; text-decoration: none; color: inherit;
      border-inline-start: 4px solid var(--mat-sys-outline-variant); transition: transform 120ms ease, box-shadow 120ms ease; }
    .card:hover { transform: translateY(-2px); box-shadow: var(--erp-shadow-lg); }
    .card.ok { border-inline-start-color: var(--erp-success); } .card.warn { border-inline-start-color: var(--erp-warning); }
    .card.ko { border-inline-start-color: var(--erp-danger); }
    .head { display: flex; align-items: center; gap: 6px; } .title { flex: 1; font-size: 13px; color: var(--mat-sys-on-surface-variant); }
    .alert { color: var(--erp-danger); } .lock { opacity: .6; font-size: 18px; width: 18px; height: 18px; }
    .value { font-size: 26px; font-weight: 700; letter-spacing: -0.02em; font-variant-numeric: tabular-nums; }
    .value.masked { display: inline-flex; gap: 6px; align-items: center; font-size: 15px; font-weight: 500; opacity: .7; }
    .spark { width: 100%; height: 36px; color: var(--mat-sys-primary); }
    .card.ok .spark { color: var(--erp-success); } .card.warn .spark { color: var(--erp-warning); } .card.ko .spark { color: var(--erp-danger); }
    .foot { display: flex; gap: 10px; flex-wrap: wrap; font-size: 12px; opacity: .85; } .level { font-weight: 600; }
    .empty { opacity: .7; }`,
})
export class BiDashboards {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly lang = inject(LanguageService);
  protected readonly company = inject(CompanyContext);
  readonly code = input<string>();
  protected readonly tabs = BI_TABS;
  protected readonly list = signal<Row[]>([]);
  protected readonly board = signal<Row | null>(null);
  protected readonly month = signal(monthStart());
  protected readonly selected = computed(() => this.code() ?? (this.list()[0]?.['code'] as string | undefined));
  protected readonly cards = computed(() => (this.board()?.['cards'] as Row[] | undefined) ?? []);
  protected readonly tone = tone;
  protected readonly format = formatValue;
  protected readonly dotsOf = dots;

  constructor() {
    this.api.get<Row[]>('bi/dashboards').subscribe({ next: (l) => this.list.set(l), error: (e) => this.notify.error(e) });
    effect(() => {
      const c = this.company.current();
      const code = this.selected();
      const month = this.month();
      if (c && code) {
        untracked(() => this.load(c.id, code, month));
      }
    });
  }

  private load(companyId: string, code: string, month: string): void {
    this.board.set(null);
    this.api.get<Row>(`bi/companies/${companyId}/dashboards/${code}`, { month }).subscribe({
      next: (b) => this.board.set(b),
      error: (e) => this.notify.error(e),
    });
  }

  name(r: Row): string {
    return label(r, this.lang.current());
  }

  spark(c: Row): string {
    const trend = (c['trend'] as Row[] | undefined) ?? [];
    return polyline(trend.map((t) => (t['value'] === null ? null : Number(t['value']))), 160, 36);
  }

  setMonth(v: string): void {
    if (v) {
      this.month.set(`${v}-01`);
    }
  }

  compute(): void {
    const c = this.company.current();
    if (!c) {
      return;
    }
    this.api.post<Row[]>(`bi/companies/${c.id}/snapshots`, {}, { month: this.month() }).subscribe({
      next: () => {
        this.notify.ok('bi.computed');
        const code = this.selected();
        if (code) {
          this.load(c.id, code, this.month());
        }
      },
      error: (e) => this.notify.error(e),
    });
  }

  freeze(): void {
    const c = this.company.current();
    if (!c) {
      return;
    }
    this.api.post<Row>(`bi/companies/${c.id}/snapshots/freeze`, {}, { month: this.month() }).subscribe({
      next: () => {
        this.notify.ok('bi.frozen');
        const code = this.selected();
        if (code) {
          this.load(c.id, code, this.month());
        }
      },
      error: (e) => this.notify.error(e),
    });
  }
}
