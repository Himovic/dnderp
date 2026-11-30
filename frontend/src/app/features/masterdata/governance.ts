import { JsonPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { MdNav } from './md-nav';

/** Data quality dashboard (Annexe I): owners, completeness, duplicates, RIBs awaiting call-back. */
@Component({
  selector: 'erp-governance',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MdNav, JsonPipe, TranslatePipe],
  template: `
    <erp-md-nav />
    <h1>{{ 'md.governance' | translate }}</h1>
    @if (data(); as d) { <pre data-testid="governance">{{ d | json }}</pre> }
  `,
})
export class Governance {
  protected readonly data = signal<unknown>(null);

  constructor() {
    const api = inject(ApiClient);
    const company = inject(CompanyContext);
    effect(() => {
      const c = company.current();
      if (c) {
        api.get('masterdata/governance/quality', { companyId: c.id }).subscribe({ next: (d) => this.data.set(d), error: () => undefined });
      }
    });
  }
}
