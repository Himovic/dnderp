import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

/** Purchasing alerts and goods in quality quarantine (decision by quality, another user than the receiver). */
@Component({
  selector: 'erp-purchasing-alerts',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, SimpleTable, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    <h1>{{ 'pur.alerts' | translate }}</h1>
    <erp-simple-table [columns]="columns" [rows]="alerts()" testId="alerts" />
    <h2>{{ 'pur.quarantine' | translate }}</h2>
    <mat-form-field appearance="outline" class="reason"><mat-label>{{ 'pur.rejectReason' | translate }}</mat-label>
      <input matInput [(ngModel)]="rejectReason" data-testid="quality-reason" /></mat-form-field>
    <table class="lines" data-testid="quarantine">
      @for (q of quarantine(); track q['id']) {
        <tr data-testid="quarantine-line"><td>{{ q['number'] }}</td><td>{{ q['lot_number'] }}</td>
          <td>{{ q['qty_primary'] }}</td><td>{{ q['qty_secondary'] }}</td><td>{{ q['receiver'] }}</td>
          <td><button mat-button (click)="decide(q, true)" data-testid="quality-accept">{{ 'pur.accept' | translate }}</button>
            <button mat-button (click)="decide(q, false)" data-testid="quality-reject">{{ 'pur.reject' | translate }}</button></td></tr>
      }
    </table>
  `,
  styles: `.lines td { padding: 4px 8px; } .reason { width: 100%; }`,
})
export class Alerts {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = PUR_TABS;
  protected readonly alerts = signal<Row[]>([]);
  protected readonly quarantine = signal<Row[]>([]);
  protected rejectReason = '';
  protected readonly columns: SimpleColumn<Row>[] = [
    { key: 'type', label: 'pur.alertType', value: (a) => a['type'] },
    { key: 'reference', label: 'fin.reference', value: (a) => a['reference'] },
    { key: 'label', label: 'fin.label', value: (a) => a['label'] ?? '' },
    { key: 'date', label: 'fin.date', value: (a) => a['date'] },
  ];

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    const id = this.company.current()?.id;
    this.api.get<Row[]>(`purchasing/companies/${id}/alerts`).subscribe({ next: (a) => this.alerts.set(a), error: () => undefined });
    this.api.get<Page<Row>>(`purchasing/companies/${id}/quarantine`, { size: 200 })
      .subscribe({ next: (q) => this.quarantine.set(q.content), error: () => undefined });
  }

  decide(q: Row, accepted: boolean): void {
    const note = accepted ? null : this.rejectReason;
    this.api.post(`purchasing/receipt-lines/${q['id']}/quality`, { accepted, note }).subscribe({
      next: () => this.load(), error: (e) => this.notify.error(e),
    });
  }
}
