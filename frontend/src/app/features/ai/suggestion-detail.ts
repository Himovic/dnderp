import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { AI_STYLES, AI_TABS, ChartPoint, Row, path, projector } from './ai.routes';

const W = 720;
const H = 240;

interface Chart {
  hist: string; fc: string; band: string; anomalies: ChartPoint[]; target: number | null;
  labels: { x: number; text: string }[]; ticks: { y: number; text: string }[];
}

/**
 * A proposal of the assistant: forecast (history, forecast and its interval), anomalies (marked on the history) or
 * invoice fields (with confidence). The user accepts it with a comment (an anomaly needs the analysis) or rejects it.
 */
@Component({
  selector: 'erp-ai-suggestion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, SimpleTable, StatusChip, RouterLink, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="ai" prefix="ai" [tabs]="tabs" />
    @if (s(); as x) {
      <erp-page-header [title]="('ai.kind.' + x['kind'] | translate) + ' — ' + x['subject']" icon="lightbulb">
        <a mat-stroked-button routerLink="/ai/suggestions"><mat-icon>arrow_back</mat-icon>{{ 'ai.suggestions' | translate }}</a>
      </erp-page-header>
      <div class="row erp-card">
        <erp-status [status]="x['status']" [label]="'ai.status.' + x['status'] | translate" data-testid="ai-suggestion-status" />
        <span class="muted">{{ 'ai.requestedBy' | translate }} {{ x['created_by'] }} · {{ time(x['created_at']) }}</span>
        @if (x['decided_by']) { <span>{{ 'ai.decidedBy' | translate }} {{ x['decided_by'] }} · {{ x['decision_comment'] }}</span> }
        @if (x['applied_reference']) { <span data-testid="ai-applied">{{ 'ai.applied' | translate }} : {{ x['applied_reference'] }}</span> }
      </div>
      @if (chart(); as c) {
        <div class="erp-card row" style="flex-direction: column; align-items: stretch">
          <div class="legend">
            <span class="h">{{ 'ai.history' | translate }}</span>
            @if (x['kind'] === 'FORECAST') { <span class="f">{{ 'ai.forecastSeries' | translate }}</span> }
            @if (x['kind'] === 'ANOMALY') { <span class="a">{{ 'ai.anomaly' | translate }}</span> }
            @if (c.target !== null) { <span class="t">{{ 'ai.currentTarget' | translate }}</span> }
          </div>
          <svg class="chart" [attr.viewBox]="'0 0 ' + w + ' ' + h" preserveAspectRatio="none" data-testid="ai-chart">
            @for (t of c.ticks; track $index) { <text x="2" [attr.y]="t.y">{{ t.text }}</text> }
            @if (c.band) { <polygon class="band" [attr.points]="c.band" /> }
            @if (c.target !== null) { <line class="target" x1="24" [attr.x2]="w - 24" [attr.y1]="c.target" [attr.y2]="c.target" stroke-width="1.5" /> }
            <polyline class="hist" [attr.points]="c.hist" fill="none" stroke-width="2" />
            @if (c.fc) { <polyline class="fc" [attr.points]="c.fc" fill="none" stroke-width="2" /> }
            @for (a of c.anomalies; track $index) { <circle class="anomaly" [attr.cx]="a.x" [attr.cy]="a.y" r="6" /> }
            @for (l of c.labels; track $index) { <text [attr.x]="l.x" [attr.y]="h - 6" text-anchor="middle">{{ l.text }}</text> }
          </svg>
        </div>
      }
      @if (x['kind'] === 'FORECAST') {
        <h3>{{ 'ai.forecastSeries' | translate }} <span class="muted">({{ result()['method'] }}, RMSE {{ result()['rmse'] }})</span></h3>
        <erp-simple-table [columns]="forecastColumns" [rows]="forecastRows()" testId="ai-forecast-table" />
      }
      @if (x['kind'] === 'ANOMALY') {
        <h3>{{ 'ai.anomalies' | translate }} <span class="muted">({{ 'ai.threshold' | translate }} {{ result()['threshold'] }})</span></h3>
        <erp-simple-table [columns]="anomalyColumns" [rows]="anomalyRows()" testId="ai-anomaly-table" />
      }
      @if (x['kind'] === 'EXTRACTION') {
        <h3>{{ 'ai.fields' | translate }} <span class="muted">({{ 'ai.confidence' | translate }} {{ pct(result()['confidence']) }})</span></h3>
        <erp-simple-table [columns]="fieldColumns" [rows]="fieldRows()" testId="ai-fields" />
      }
      @if (x['status'] === 'PROPOSED') {
        <div class="row erp-card" data-testid="ai-decision">
          @if (x['kind'] === 'FORECAST') {
            <label>{{ 'ai.target' | translate }} <input type="number" [value]="value()" (input)="value.set($any($event.target).value)" data-testid="ai-target" /></label>
          }
          <input class="grow" [placeholder]="(x['kind'] === 'ANOMALY' ? 'ai.analysis' : 'ai.comment') | translate" [value]="comment()"
            (input)="comment.set($any($event.target).value)" data-testid="ai-comment" />
          <button mat-flat-button (click)="decide('accept')" data-testid="ai-accept"><mat-icon>check</mat-icon>{{ 'ai.accept' | translate }}</button>
          <button mat-stroked-button (click)="decide('reject')" data-testid="ai-reject"><mat-icon>close</mat-icon>{{ 'ai.reject' | translate }}</button>
        </div>
        <p class="muted">{{ 'ai.decisionHint.' + x['kind'] | translate }}</p>
      }
    }
  `,
  styles: AI_STYLES,
})
export class SuggestionDetail {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id');
  protected readonly tabs = AI_TABS;
  protected readonly w = W;
  protected readonly h = H;
  protected readonly s = signal<Row | null>(null);
  protected readonly comment = signal('');
  protected readonly value = signal('');
  protected readonly result = computed(() => (this.s()?.['result'] as Row) ?? {});
  protected readonly history = computed(() => ((this.result()['history'] as Row[]) ?? []).map((p) => ({ period: String(p['period']), value: Number(p['value']) })));
  protected readonly forecastRows = computed<Row[]>(() => {
    const r = this.result();
    const periods = (r['periods'] as string[]) ?? [];
    return periods.map((p, i) => ({
      period: p, value: (r['values'] as number[])[i], lower: (r['lower'] as number[])?.[i], upper: (r['upper'] as number[])?.[i],
    }));
  });
  protected readonly anomalyRows = computed(() => (this.result()['anomalies'] as Row[]) ?? []);
  protected readonly fieldRows = computed<Row[]>(() =>
    ['invoice_number', 'invoice_date', 'nif', 'net', 'vat', 'gross'].map((f) => ({ field: f, value: this.result()[f] ?? null })));
  protected readonly chart = computed<Chart | null>(() => {
    const x = this.s();
    const hist = this.history();
    if (!x || x['kind'] === 'EXTRACTION' || hist.length === 0) {
      return null;
    }
    const fc = this.forecastRows();
    const target = this.result()['currentTarget'];
    const targetValue = target === null || target === undefined ? null : Number(target);
    const all = [...hist.map((p) => p.value), ...fc.flatMap((f) => [Number(f['value']), Number(f['lower'] ?? f['value']), Number(f['upper'] ?? f['value'])])];
    if (targetValue !== null) {
      all.push(targetValue);
    }
    const count = hist.length + fc.length;
    const p = projector(all, count, W, H);
    const histPts = hist.map((h, i) => p(i, h.value));
    const last = hist.length - 1;
    const fcPts = fc.length ? [p(last, hist[last].value), ...fc.map((f, i) => p(last + 1 + i, Number(f['value'])))] : [];
    const upper = fc.map((f, i) => p(last + 1 + i, Number(f['upper'] ?? f['value'])));
    const lower = fc.map((f, i) => p(last + 1 + i, Number(f['lower'] ?? f['value']))).reverse();
    const anomalies = this.anomalyRows().map((a) => p(Number(a['index']), Number(a['value'])));
    const periods = [...hist.map((h) => h.period), ...fc.map((f) => String(f['period']))];
    const every = Math.max(1, Math.ceil(periods.length / 8));
    const nums = all.filter((v) => Number.isFinite(v));
    const min = Math.min(...nums);
    const max = Math.max(...nums);
    return {
      hist: path(histPts),
      fc: path(fcPts),
      band: fc.length ? path([p(last, hist[last].value), ...upper, ...lower]) : '',
      anomalies,
      target: targetValue === null ? null : p(0, targetValue).y,
      labels: periods.map((t, i) => ({ x: p(i, 0).x, text: t.substring(0, 7) })).filter((_, i) => i % every === 0),
      ticks: [{ y: p(0, max).y + 4, text: this.num(max) }, { y: p(0, min).y, text: this.num(min) }],
    };
  });
  protected readonly forecastColumns: SimpleColumn<Row>[] = [
    { key: 'period', label: 'ai.period', value: (r) => String(r['period']).substring(0, 7) },
    { key: 'value', label: 'ai.forecastValue', value: (r) => r['value'], numeric: true },
    { key: 'lower', label: 'ai.lower', value: (r) => r['lower'], numeric: true },
    { key: 'upper', label: 'ai.upper', value: (r) => r['upper'], numeric: true },
  ];
  protected readonly anomalyColumns: SimpleColumn<Row>[] = [
    { key: 'period', label: 'ai.period', value: (r) => String(r['period']).substring(0, 7) },
    { key: 'value', label: 'ai.value', value: (r) => r['value'], numeric: true },
    { key: 'median', label: 'ai.median', value: (r) => r['median'], numeric: true },
    { key: 'score', label: 'ai.score', value: (r) => r['score'], numeric: true },
    { key: 'direction', label: 'ai.direction', value: (r) => this.translate.instant('ai.dir.' + r['direction']) },
  ];
  protected readonly fieldColumns: SimpleColumn<Row>[] = [
    { key: 'field', label: 'ai.field', value: (r) => this.translate.instant('ai.invoiceField.' + r['field']) },
    { key: 'value', label: 'ai.value', value: (r) => r['value'] ?? '—' },
  ];

  constructor() {
    this.load();
  }

  time(v: unknown): string {
    return v ? String(v).substring(0, 16).replace('T', ' ') : '';
  }

  pct(v: unknown): string {
    return v === null || v === undefined ? '—' : `${Math.round(Number(v) * 100)} %`;
  }

  num(v: number): string {
    return v.toLocaleString('fr-FR', { maximumFractionDigits: 1 });
  }

  load(): void {
    this.api.get<Row>(`ai/suggestions/${this.id}`).subscribe({
      next: (s) => {
        this.s.set(s);
        const values = ((s['result'] as Row)?.['values'] as number[]) ?? [];
        this.value.set(values.length ? String(Math.round(values[0] * 100) / 100) : '');
      },
      error: (e) => this.notify.error(e),
    });
  }

  decide(action: 'accept' | 'reject'): void {
    const body: Row = { comment: this.comment() };
    if (action === 'accept' && this.s()?.['kind'] === 'FORECAST' && this.value() !== '') {
      body['value'] = Number(this.value());
    }
    this.api.post<Row>(`ai/suggestions/${this.id}/${action}`, body).subscribe({
      next: (s) => {
        this.notify.ok(action === 'accept' ? 'ai.accepted' : 'ai.rejected');
        this.s.set(s);
      },
      error: (e) => this.notify.error(e),
    });
  }
}
