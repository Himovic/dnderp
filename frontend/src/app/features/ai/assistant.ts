import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { LanguageService } from '../../core/i18n/language.service';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { AI_STYLES, AI_TABS, Row } from './ai.routes';

/** Entry points of the assistant: forecast / anomalies of a KPI history, reading of a supplier invoice PDF. */
@Component({
  selector: 'erp-ai-assistant',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="ai" prefix="ai" [tabs]="tabs" />
    <erp-page-header [title]="'ai.assistant' | translate" icon="psychology" [subtitle]="'ai.assistantHint' | translate">
      @if (available() !== null) {
        <erp-status [status]="available() ? 'OK' : 'DOWN'" [label]="(available() ? 'ai.available' : 'ai.unavailable') | translate" data-testid="ai-status" />
      }
    </erp-page-header>
    @if (available() === false) { <p class="row erp-card muted" data-testid="ai-down">{{ 'ai.downHint' | translate }}</p> }
    <div class="cols">
      <div class="panel erp-card" data-testid="ai-kpi-panel">
        <h2><mat-icon>trending_up</mat-icon>{{ 'ai.kpiTitle' | translate }}</h2>
        <p class="muted">{{ 'ai.kpiHint' | translate }}</p>
        <label>{{ 'ai.kpi' | translate }}
          <select (change)="kpi.set($any($event.target).value)" data-testid="ai-kpi">
            @for (k of kpis(); track k['code']) { <option [value]="k['code']" [selected]="k['code'] === kpi()">{{ k['code'] }} — {{ name(k) }}</option> }
          </select>
        </label>
        <label>{{ 'ai.horizon' | translate }}
          <input type="number" min="1" max="24" [value]="horizon()" (input)="horizon.set(+$any($event.target).value)" data-testid="ai-horizon" />
        </label>
        <div class="actions">
          <button mat-flat-button (click)="forecast()" [disabled]="!kpi() || busy()" data-testid="ai-forecast"><mat-icon>timeline</mat-icon>{{ 'ai.forecast' | translate }}</button>
          <button mat-stroked-button (click)="anomalies()" [disabled]="!kpi() || busy()" data-testid="ai-anomalies"><mat-icon>troubleshoot</mat-icon>{{ 'ai.detectAnomalies' | translate }}</button>
        </div>
      </div>
      <div class="panel erp-card" data-testid="ai-invoice-panel">
        <h2><mat-icon>document_scanner</mat-icon>{{ 'ai.invoiceTitle' | translate }}</h2>
        <p class="muted">{{ 'ai.invoiceHint' | translate }}</p>
        <input type="file" accept="application/pdf" (change)="file.set($any($event.target).files?.[0] ?? null)" data-testid="ai-invoice-file" />
        <div class="actions">
          <button mat-flat-button (click)="extract()" [disabled]="!file() || busy()" data-testid="ai-extract"><mat-icon>auto_awesome</mat-icon>{{ 'ai.extract' | translate }}</button>
        </div>
      </div>
    </div>
  `,
  styles: AI_STYLES,
})
export class AiAssistant {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly router = inject(Router);
  private readonly lang = inject(LanguageService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = AI_TABS;
  protected readonly available = signal<boolean | null>(null);
  protected readonly kpis = signal<Row[]>([]);
  protected readonly kpi = signal('');
  protected readonly horizon = signal(3);
  protected readonly file = signal<File | null>(null);
  protected readonly busy = signal(false);

  constructor() {
    this.api.get<Row>('ai/status').subscribe({ next: (s) => this.available.set(!!s['available']), error: (e) => this.notify.error(e) });
    effect(() => {
      const c = this.company.current();
      if (!c) {
        return;
      }
      untracked(() => this.api.get<Row[]>(`bi/companies/${c.id}/kpis`).subscribe({
        next: (k) => {
          const visible = k.filter((x) => !x['masked']);
          this.kpis.set(visible);
          if (!visible.some((x) => x['code'] === this.kpi())) {
            this.kpi.set(String(visible[0]?.['code'] ?? ''));
          }
        },
        error: () => this.kpis.set([]),
      }));
    });
  }

  name(k: Row): string {
    return String(k['label_' + this.lang.current()] ?? k['label_fr'] ?? '');
  }

  private open(s: Row): void {
    this.busy.set(false);
    this.router.navigate(['/ai/suggestions', s['id']]);
  }

  private failed(e: unknown): void {
    this.busy.set(false);
    this.notify.error(e);
  }

  forecast(): void {
    this.busy.set(true);
    this.api.post<Row>(`ai/companies/${this.company.current()?.id}/kpis/${this.kpi()}/forecast`, {}, { horizon: this.horizon() })
      .subscribe({ next: (s) => this.open(s), error: (e) => this.failed(e) });
  }

  anomalies(): void {
    this.busy.set(true);
    this.api.post<Row>(`ai/companies/${this.company.current()?.id}/kpis/${this.kpi()}/anomalies`)
      .subscribe({ next: (s) => this.open(s), error: (e) => this.failed(e) });
  }

  extract(): void {
    const f = this.file();
    if (!f) {
      return;
    }
    this.busy.set(true);
    this.api.upload<Row>(`ai/companies/${this.company.current()?.id}/invoice-extraction`, f)
      .subscribe({ next: (s) => this.open(s), error: (e) => this.failed(e) });
  }
}
