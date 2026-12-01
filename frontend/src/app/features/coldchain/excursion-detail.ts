import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { COLD_TABS, Row } from './coldchain.routes';

/** Excursion: blocked lots, non-conformity, acknowledgement by quality once ended. */
@Component({
  selector: 'erp-excursion-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, RouterLink, TranslatePipe],
  template: `
    <erp-tab-nav base="coldchain" prefix="cold" [tabs]="tabs" />
    @if (e(); as e) {
      <erp-page-header [title]="e['number'] + ' — ' + e['sensor_code']" icon="device_thermostat"
        [subtitle]="e['sensor_name'] + ' · ' + ('cold.peak' | translate) + ' ' + e['peak_value'] + ' °C'">
        <erp-status data-testid="excursion-status" [status]="e['status']" [label]="'cold.status.' + e['status'] | translate" />
      </erp-page-header>
      <div class="facts">
        <div class="erp-card"><span>{{ 'cold.start' | translate }}</span><strong>{{ t(e['started_at']) }}</strong></div>
        <div class="erp-card"><span>{{ 'cold.end' | translate }}</span><strong>{{ t(e['ended_at']) }}</strong></div>
        <div class="erp-card"><span>NC</span><strong>@if (e['nonconformity_id']) {
          <a [routerLink]="['/quality/nonconformities', e['nonconformity_id']]">{{ 'cold.openNc' | translate }}</a> } @else { — }</strong></div>
        @if (e['decision']) { <div class="erp-card"><span>{{ 'cold.decision' | translate }}</span>
          <strong>{{ 'cold.decisions.' + e['decision'] | translate }} — {{ e['acknowledged_by'] }}</strong></div> }
      </div>
      <table class="lines" data-testid="excursion-lots">
        <tr><th>{{ 'pur.lot' | translate }}</th><th>{{ 'inv.location' | translate }}</th><th>{{ 'field.status' | translate }}</th></tr>
        @for (l of lots(); track l['lot_id'] + '' + l['location_id']) {
          <tr><td><a [routerLink]="['/inventory/lots', l['lot_id']]">{{ l['lot_number'] }}</a></td><td>{{ l['location_code'] }}</td><td>{{ l['lot_status'] }}</td></tr>
        }
      </table>
      @if (e['status'] === 'CONFIRMED') {
        <section class="erp-card row">
          <select [(ngModel)]="decision" data-testid="excursion-decision">
            <option value="PRODUCT_SAFE">{{ 'cold.decisions.PRODUCT_SAFE' | translate }}</option>
            <option value="PRODUCT_AT_RISK">{{ 'cold.decisions.PRODUCT_AT_RISK' | translate }}</option>
          </select>
          <input class="grow" [(ngModel)]="comment" [placeholder]="'qua.comment' | translate" data-testid="excursion-comment" />
          <button mat-flat-button (click)="acknowledge()" data-testid="excursion-ack"><mat-icon>task_alt</mat-icon>{{ 'cold.acknowledge' | translate }}</button>
        </section>
      }
    }
  `,
  styles: QUA_STYLES,
})
export class ExcursionDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = COLD_TABS;
  protected readonly e = signal<Row | null>(null);
  protected decision = 'PRODUCT_SAFE';
  protected comment = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`coldchain/excursions/${id}`).subscribe({ next: (e) => this.e.set(e),
        error: (err) => this.notify.error(err) }));
    });
  }

  protected lots(): Row[] {
    return (this.e()?.['lots'] as Row[]) ?? [];
  }

  protected t(v: unknown): string {
    return v ? String(v).slice(0, 16).replace('T', ' ') : '—';
  }

  acknowledge(): void {
    this.api.post<Row>(`coldchain/excursions/${this.id()}/acknowledge`, { decision: this.decision, comment: this.comment })
      .subscribe({ next: (e) => this.e.set(e), error: (err) => this.notify.error(err) });
  }
}
