import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { LanguageService } from '../../core/i18n/language.service';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { BI_STYLES, BI_TABS, Row, formatValue, label, monthStart, polyline, today, tone, dots } from './bi.routes';

interface Filter {
  dimension: string;
  value: string;
  label: string;
}

/**
 * Drill-down of a KPI: value over a period, breakdown by a dimension (click a bar to filter on it), monthly history,
 * then the source documents (a row opens the document); controlled export with watermark and purpose.
 */
@Component({
  selector: 'erp-bi-kpi-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="bi" prefix="bi" [tabs]="tabs" />
    <erp-page-header [title]="title()" icon="query_stats" [subtitle]="'bi.drillHint' | translate" />
    @if (kpi(); as k) {
      <div class="row erp-card">
        <label>{{ 'bi.from' | translate }} <input type="date" [value]="from()" (change)="from.set($any($event.target).value)" data-testid="bi-from" /></label>
        <label>{{ 'bi.to' | translate }} <input type="date" [value]="to()" (change)="to.set($any($event.target).value)" data-testid="bi-to" /></label>
        <label>{{ 'bi.dimension' | translate }}
          <select (change)="dim.set($any($event.target).value || null)" data-testid="bi-dimension">
            <option value="" [selected]="!dim()">—</option>
            @for (d of dimensions(); track d) { <option [value]="d" [selected]="d === dim()">{{ 'bi.dim.' + d | translate }}</option> }
          </select>
        </label>
        @if (filter(); as f) {
          <span class="filter" data-testid="bi-filter">{{ 'bi.dim.' + f.dimension | translate }} = {{ f.label }}
            <button mat-icon-button (click)="filter.set(null)" data-testid="bi-filter-clear"><mat-icon>close</mat-icon></button>
          </span>
        }
      </div>
      <div class="facts">
        <div class="erp-card big"><span>{{ 'bi.value' | translate }}</span>
          <strong [class]="'lvl-' + tone(level())" data-testid="bi-drill-value">{{ format(k['value'], k['unit']) }}</strong></div>
        <div class="erp-card"><span>{{ 'bi.warn' | translate }}</span>{{ format(k['warn_threshold'], k['unit']) }}</div>
        <div class="erp-card"><span>{{ 'bi.alert' | translate }}</span>{{ format(k['alert_threshold'], k['unit']) }}</div>
        <div class="erp-card"><span>{{ 'bi.target' | translate }}</span>{{ format(k['target'], k['unit']) }}</div>
      </div>
      @if (bars().length) {
        <h2>{{ 'bi.breakdown' | translate }} — {{ 'bi.dim.' + k['dimension'] | translate }}</h2>
        <div class="bars erp-card" data-testid="bi-breakdown">
          @for (b of bars(); track b.key) {
            <button class="bar" (click)="drillOn(b.key, b.label)" [attr.data-testid]="'bi-bar'">
              <span class="bl">{{ b.label }}</span>
              <span class="track"><span class="fill" [style.width.%]="b.pct"></span></span>
              <span class="bv">{{ format(b.value, k['unit']) }}</span>
            </button>
          }
        </div>
      }
      @if (history().length) {
        <h2>{{ 'bi.history' | translate }}</h2>
        <div class="erp-card chart" data-testid="bi-history">
          <svg viewBox="0 0 600 140" preserveAspectRatio="none" aria-hidden="true">
            <polyline [attr.points]="historyLine()" fill="none" stroke="currentColor" stroke-width="2.5" />
            @for (p of historyDots(); track $index) { <circle [attr.cx]="p[0]" [attr.cy]="p[1]" r="4" fill="currentColor" /> }
          </svg>
          <div class="months">
            @for (h of history(); track h['period']) {
              <span [class]="'lvl-' + tone(h['level'])" [title]="format(h['value'], k['unit'])">{{ $any(h['period']).substring(2, 7) }}@if (h['frozen']) {<mat-icon>lock</mat-icon>}</span>
            }
          </div>
        </div>
      }
      <h2>{{ 'bi.details' | translate }} <small>({{ total() }})</small></h2>
      <div class="erp-card scroll">
        <table class="lines" data-testid="bi-details">
          <thead><tr>@for (c of columns(); track c) { <th>{{ header(c) }}</th> }</tr></thead>
          <tbody>
            @for (r of rows(); track $index) {
              <tr [class.link]="!!r['link']" (click)="open(r)" data-testid="bi-detail-row">
                @for (c of columns(); track c) { <td>{{ cell(r[c]) }}</td> }
              </tr>
            } @empty { <tr><td>{{ 'bi.noRows' | translate }}</td></tr> }
          </tbody>
        </table>
        <div class="pager">
          <button mat-icon-button [disabled]="page() === 0" (click)="page.set(page() - 1)"><mat-icon>chevron_left</mat-icon></button>
          <span>{{ page() + 1 }} / {{ pages() || 1 }}</span>
          <button mat-icon-button [disabled]="page() + 1 >= pages()" (click)="page.set(page() + 1)" data-testid="bi-next"><mat-icon>chevron_right</mat-icon></button>
        </div>
      </div>
      <h2>{{ 'bi.export' | translate }}</h2>
      <div class="row erp-card">
        <select (change)="content.set($any($event.target).value)" data-testid="bi-export-content">
          <option value="DETAILS" [selected]="content() === 'DETAILS'">{{ 'bi.content.DETAILS' | translate }}</option>
          <option value="BREAKDOWN" [selected]="content() === 'BREAKDOWN'">{{ 'bi.content.BREAKDOWN' | translate }}</option>
          <option value="HISTORY" [selected]="content() === 'HISTORY'">{{ 'bi.content.HISTORY' | translate }}</option>
        </select>
        <input class="grow" [placeholder]="'bi.purpose' | translate" [value]="purpose()" (input)="purpose.set($any($event.target).value)" data-testid="bi-export-purpose" />
        <button mat-flat-button (click)="export()" data-testid="bi-export"><mat-icon>download</mat-icon>{{ 'bi.exportCsv' | translate }}</button>
      </div>
    }
  `,
  styles: `${BI_STYLES}
    .facts { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 12px; margin-bottom: 16px; }
    .facts > div { padding: 12px 16px; } .facts span { display: block; font-size: 12px; opacity: .7; }
    .facts .big strong { font-size: 26px; }
    .filter { display: inline-flex; align-items: center; gap: 4px; padding: 2px 4px 2px 12px; border-radius: 999px;
      background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); }
    .bars { padding: 12px 16px; display: flex; flex-direction: column; gap: 6px; margin-bottom: 16px; }
    .bar { display: grid; grid-template-columns: minmax(140px, 28%) 1fr auto; gap: 12px; align-items: center; border: 0;
      background: transparent; color: inherit; cursor: pointer; padding: 4px; border-radius: 8px; text-align: start; font: inherit; }
    .bar:hover { background: var(--mat-sys-surface-container-high); }
    .bl { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .track { height: 12px; border-radius: 6px; background: var(--mat-sys-surface-container-highest); overflow: hidden; }
    .fill { display: block; height: 100%; background: var(--mat-sys-primary); border-radius: 6px; }
    .bv { font-variant-numeric: tabular-nums; min-width: 110px; text-align: end; }
    .chart { padding: 12px 16px; margin-bottom: 16px; color: var(--mat-sys-primary); }
    .chart svg { width: 100%; height: 140px; }
    .months { display: flex; justify-content: space-between; font-size: 11px; color: inherit; }
    .months mat-icon { font-size: 11px; width: 11px; height: 11px; }
    .scroll { overflow-x: auto; padding: 8px 12px; margin-bottom: 16px; }
    tr.link { cursor: pointer; } tr.link:hover { background: var(--mat-sys-surface-container-high); }
    .pager { display: flex; align-items: center; justify-content: flex-end; gap: 8px; }`,
})
export class KpiDetail {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly router = inject(Router);
  private readonly lang = inject(LanguageService);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  readonly code = input.required<string>();
  readonly dimension = input<string>();
  readonly month = input<string>();
  protected readonly tabs = BI_TABS;
  protected readonly from = signal(monthStart());
  protected readonly to = signal(today());
  protected readonly dim = signal<string | null>(null);
  protected readonly filter = signal<Filter | null>(null);
  protected readonly kpi = signal<Row | null>(null);
  protected readonly rows = signal<Row[]>([]);
  protected readonly total = signal(0);
  protected readonly pages = signal(0);
  protected readonly page = signal(0);
  protected readonly content = signal('DETAILS');
  protected readonly purpose = signal('');
  protected readonly tone = tone;
  protected readonly format = formatValue;
  protected readonly title = computed(() => label(this.kpi(), this.lang.current()) || this.code());
  protected readonly dimensions = computed(() => String(this.kpi()?.['dimensions'] ?? '').split(',').filter((d) => !!d));
  protected readonly history = computed(() => (this.kpi()?.['history'] as Row[] | undefined) ?? []);
  protected readonly historyLine = computed(() =>
    polyline(this.history().map((h) => (h['value'] === null ? null : Number(h['value']))), 600, 140, 8));
  protected readonly historyDots = computed(() => dots(this.historyLine()));
  protected readonly bars = computed(() => {
    const points = (this.kpi()?.['breakdown'] as Row[] | undefined) ?? [];
    const max = Math.max(...points.map((p) => Math.abs(Number(p['value'] ?? 0))), 0) || 1;
    return points.map((p) => ({
      key: String(p['key']),
      label: String(p['label'] ?? p['key']),
      value: p['value'],
      pct: (Math.abs(Number(p['value'] ?? 0)) / max) * 100,
    }));
  });
  protected readonly columns = computed(() =>
    Object.keys(this.rows()[0] ?? {}).filter((c) => c !== 'link' && c !== 'id' && !c.endsWith('_id')));

  constructor() {
    effect(() => {
      const m = this.month();
      if (m) {
        untracked(() => {
          this.from.set(m);
          const d = new Date(`${m}T00:00:00`);
          const end = new Date(d.getFullYear(), d.getMonth() + 1, 0);
          const iso = `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, '0')}-${String(end.getDate()).padStart(2, '0')}`;
          this.to.set(iso < today() ? iso : today());
        });
      }
    });
    effect(() => {
      const d = this.dimension();
      untracked(() => this.dim.set(d ?? null));
    });
    effect(() => {
      const c = this.company.current();
      const q = this.query();
      const dim = this.dim();
      if (c) {
        untracked(() => {
          this.page.set(0);
          this.api.get<Row>(`bi/companies/${c.id}/kpis/${this.code()}`, { ...q, dimension: dim ?? undefined }).subscribe({
            next: (k) => this.kpi.set(k),
            error: (e) => this.notify.error(e),
          });
        });
      }
    });
    effect(() => {
      const c = this.company.current();
      const q = this.query();
      const page = this.page();
      if (c) {
        untracked(() =>
          this.api.get<Page<Row>>(`bi/companies/${c.id}/kpis/${this.code()}/details`, { ...q, page, size: 20 }).subscribe({
            next: (p) => {
              this.rows.set(p.content);
              this.total.set(p.totalElements);
              this.pages.set(p.totalPages);
            },
            error: () => undefined,
          }));
      }
    });
  }

  private readonly query = computed(() => ({
    from: this.from(),
    to: this.to(),
    filterDimension: this.filter()?.dimension,
    filterValue: this.filter()?.value,
  }));

  protected level(): unknown {
    const k = this.kpi();
    if (!k || k['value'] === null || k['value'] === undefined) {
      return 'NONE';
    }
    const v = Number(k['value']);
    const higher = k['higher_is_better'] === true;
    const alert = k['alert_threshold'] === null ? null : Number(k['alert_threshold']);
    const warn = k['warn_threshold'] === null ? null : Number(k['warn_threshold']);
    if (alert !== null && (higher ? v < alert : v > alert)) {
      return 'ALERT';
    }
    if (warn !== null && (higher ? v < warn : v > warn)) {
      return 'WARN';
    }
    return 'OK';
  }

  drillOn(key: string, text: string): void {
    const d = this.dim();
    if (!d) {
      return;
    }
    this.filter.set({ dimension: d, value: key, label: text });
    const next = this.dimensions().find((x) => x !== d);
    this.dim.set(next ?? d);
  }

  /** Column title: translated when known, otherwise the column name made readable. */
  header(c: string): string {
    const key = `bi.col.${c}`;
    const t = this.translate.instant(key) as string;
    return t !== key ? t : c.charAt(0).toUpperCase() + c.slice(1).replace(/_/g, ' ');
  }

  cell(v: unknown): string {
    if (v === null || v === undefined) {
      return '';
    }
    if (typeof v === 'number') {
      return v.toLocaleString('fr-FR', { maximumFractionDigits: 3 });
    }
    return String(v);
  }

  open(r: Row): void {
    if (r['link']) {
      this.router.navigateByUrl(String(r['link']));
    }
  }

  export(): void {
    const c = this.company.current();
    const k = this.kpi();
    if (!c || !k) {
      return;
    }
    const q = this.query();
    const body = { content: this.content(), from: q.from, to: q.to, dimension: k['dimension'] ?? this.dimensions()[0] ?? null,
      filterDimension: q.filterDimension ?? null, filterValue: q.filterValue ?? null, purpose: this.purpose() || null };
    this.api.postBlob(`bi/companies/${c.id}/kpis/${this.code()}/export`, body).subscribe({
      next: (blob) => {
        const a = document.createElement('a');
        a.href = URL.createObjectURL(blob);
        a.download = `${this.code()}-${this.content().toLowerCase()}-${q.from}.csv`;
        a.click();
        URL.revokeObjectURL(a.href);
        this.notify.ok('bi.exported');
      },
      error: (e) => this.blobError(e),
    });
  }

  /** The problem detail of a blob response is JSON inside a Blob. */
  private blobError(e: { error?: unknown }): void {
    if (e?.error instanceof Blob) {
      e.error.text().then((t) => {
        try {
          this.notify.error({ error: JSON.parse(t) });
        } catch {
          this.notify.error(e);
        }
      });
    } else {
      this.notify.error(e);
    }
  }
}
