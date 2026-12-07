import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { AI_STYLES, AI_TABS, Row } from './ai.routes';

/** Proposals of the assistant with their decision (who, when, why, what was applied). */
@Component({
  selector: 'erp-ai-suggestions',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, TranslatePipe],
  template: `
    <erp-tab-nav base="ai" prefix="ai" [tabs]="tabs" />
    <erp-page-header [title]="'ai.suggestions' | translate" icon="lightbulb" [subtitle]="'ai.suggestionsHint' | translate" />
    <div class="row erp-card">
      <select (change)="kind.set($any($event.target).value)" data-testid="ai-filter-kind">
        <option value="">{{ 'ai.allKinds' | translate }}</option>
        @for (k of kinds; track k) { <option [value]="k">{{ 'ai.kind.' + k | translate }}</option> }
      </select>
      <select (change)="status.set($any($event.target).value)" data-testid="ai-filter-status">
        <option value="">{{ 'ai.allStatuses' | translate }}</option>
        @for (s of statuses; track s) { <option [value]="s">{{ 'ai.status.' + s | translate }}</option> }
      </select>
    </div>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="ai-suggestions" (rowClick)="open($event)" />
    }
  `,
  styles: AI_STYLES,
})
export class AiSuggestions {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = AI_TABS;
  protected readonly kinds = ['FORECAST', 'ANOMALY', 'EXTRACTION'];
  protected readonly statuses = ['PROPOSED', 'ACCEPTED', 'REJECTED'];
  protected readonly kind = signal('');
  protected readonly status = signal('');
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.kind()}-${this.status()}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'at', label: 'ai.createdAt', value: (r) => String(r['created_at'] ?? '').substring(0, 16).replace('T', ' ') },
    { key: 'kind', label: 'ai.kindLabel', value: (r) => this.translate.instant('ai.kind.' + r['kind']) },
    { key: 'subject', label: 'ai.subject', value: (r) => r['subject'] as string },
    { key: 'by', label: 'ai.requestedBy', value: (r) => r['created_by'] as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('ai.status.' + r['status']), status: (r) => String(r['status']) },
    { key: 'decided', label: 'ai.decidedBy', value: (r) => (r['decided_by'] ?? '') as string },
    { key: 'comment', label: 'ai.comment', value: (r) => (r['decision_comment'] ?? '') as string },
    { key: 'ref', label: 'ai.applied', value: (r) => (r['applied_reference'] ?? '') as string },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`ai/companies/${this.company.current()?.id}/suggestions`, {
      kind: this.kind(), status: this.status(), page: r.page, size: r.size,
    });

  open(r: Row): void {
    this.router.navigate(['/ai/suggestions', r['id']]);
  }
}
