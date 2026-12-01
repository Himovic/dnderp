import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row } from './quality.routes';

interface Entry { value: number | null; ok: string; instrument: string; reagent: string }

/** Inspection lot: sampling (PCI 0), results against tolerances (PCI 1), decision, derogation, NC. */
@Component({
  selector: 'erp-inspection-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    @if (i(); as i) {
      <erp-page-header [title]="i['number'] + ''" icon="fact_check"
        [subtitle]="i['item_code'] + ' — ' + i['item_name'] + ' · ' + ('pur.lot' | translate) + ' ' + i['lot_number'] + ' · ' + i['plan_code']">
        <erp-status data-testid="insp-status" [status]="i['status']" [label]="'qua.status.' + i['status'] | translate" />
      </erp-page-header>
      <div class="facts">
        <div class="erp-card"><span>{{ 'qua.plan' | translate }}</span><strong>{{ i['plan_name'] }}</strong></div>
        <div class="erp-card"><span>{{ 'qua.sample' | translate }}</span><strong>{{ i['sample_size'] }}</strong></div>
        <div class="erp-card"><span>{{ 'qua.lotStatus' | translate }}</span><strong data-testid="insp-lot-status">{{ i['lot_status'] }}</strong></div>
        <div class="erp-card"><span>{{ 'qua.conform' | translate }}</span>
          <strong data-testid="insp-conform" [class.ko]="i['conform'] === false" [class.ok]="i['conform'] === true">
            {{ i['conform'] === null || i['conform'] === undefined ? '—' : (i['conform'] ? ('qua.yes' | translate) : ('qua.no' | translate)) }}</strong></div>
      </div>
      @if (i['status'] === 'OPEN') {
        <section class="erp-card row"><button mat-flat-button (click)="act('sample')" data-testid="insp-sample">
          <mat-icon>science</mat-icon>{{ 'qua.doSample' | translate }}</button></section>
      }
      <table class="lines" data-testid="insp-chars">
        <tr><th>{{ 'qua.characteristic' | translate }}</th><th>{{ 'qua.tolerance' | translate }}</th><th>{{ 'qua.result' | translate }}</th>
          <th>{{ 'qua.instrument' | translate }}</th><th>{{ 'qua.reagent' | translate }}</th><th></th></tr>
        @for (c of chars(); track c['id']; let n = $index) {
          <tr data-testid="insp-char">
            <td>{{ c['name'] }} @if (c['unit']) { ({{ c['unit'] }}) }</td>
            <td>{{ c['kind'] === 'ATTRIBUTE' ? 'OK / NOK' : '[' + (c['min_value'] ?? '') + ' ; ' + (c['max_value'] ?? '') + ']' }}</td>
            <td>@if (editable()) {
                @if (c['kind'] === 'ATTRIBUTE') {
                  <select [(ngModel)]="entries[n].ok" [attr.data-testid]="'res-ok-' + n"><option value="">—</option><option value="true">OK</option><option value="false">NOK</option></select>
                } @else { <input type="number" [(ngModel)]="entries[n].value" [attr.data-testid]="'res-value-' + n" /> }
              } @else { {{ c['kind'] === 'ATTRIBUTE' ? (c['attribute_ok'] === null ? '' : c['attribute_ok'] ? 'OK' : 'NOK') : c['measured_value'] }} }</td>
            <td>@if (editable() && c['instrument_required']) {
                <select [(ngModel)]="entries[n].instrument" [attr.data-testid]="'res-instrument-' + n"><option value="">—</option>
                  @for (s of instruments(); track s['id']) { <option [value]="s['id']">{{ s['code'] }}</option> }</select> }</td>
            <td>@if (editable() && c['reagent_required']) { <input [(ngModel)]="entries[n].reagent" [attr.data-testid]="'res-reagent-' + n" /> }
              @else { {{ c['reagent_lot'] ?? '' }} }</td>
            <td [class.ko]="c['conform'] === false" [class.ok]="c['conform'] === true">{{ c['conform'] === null ? '' : c['conform'] ? '✓' : '✗' }}</td>
          </tr>
        }
      </table>
      @if (editable()) {
        <section class="erp-card row"><button mat-flat-button (click)="record()" data-testid="insp-record">
          <mat-icon>save</mat-icon>{{ 'qua.recordResults' | translate }}</button></section>
      }
      @if (i['status'] === 'MEASURED') {
        <section class="erp-card row">
          <input class="grow" [(ngModel)]="comment" [placeholder]="'qua.comment' | translate" data-testid="insp-comment" />
          <button mat-flat-button (click)="decide(true)" data-testid="insp-accept"><mat-icon>check</mat-icon>{{ 'qua.accept' | translate }}</button>
          <button mat-stroked-button (click)="decide(false)" data-testid="insp-reject"><mat-icon>close</mat-icon>{{ 'qua.reject' | translate }}</button>
          <button mat-stroked-button (click)="derogate()" data-testid="insp-derogate"><mat-icon>gavel</mat-icon>{{ 'qua.derogate' | translate }}</button>
          <button mat-stroked-button (click)="declareNc()" data-testid="insp-nc"><mat-icon>report</mat-icon>{{ 'qua.declareNc' | translate }}</button>
        </section>
      }
      @if (i['decision_comment']) { <p data-testid="insp-decision">{{ i['decided_by'] }} : {{ i['decision_comment'] }}</p> }
    }
  `,
  styles: QUA_STYLES,
})
export class InspectionDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly router = inject(Router);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly i = signal<Row | null>(null);
  protected readonly instruments = signal<Row[]>([]);
  protected entries: Entry[] = [];
  protected comment = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`quality/companies/${c.id}/instruments`).subscribe({
          next: (s) => this.instruments.set(s), error: () => undefined }));
      }
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`quality/inspections/${id}`).subscribe({ next: (i) => this.show(i), error: (e) => this.notify.error(e) });
  }

  private show(i: Row): void {
    this.i.set(i);
    this.entries = this.chars().map((c) => ({ value: (c['measured_value'] as number) ?? null,
      ok: c['attribute_ok'] === null || c['attribute_ok'] === undefined ? '' : String(c['attribute_ok']),
      instrument: (c['instrument_id'] as string) ?? '', reagent: (c['reagent_lot'] as string) ?? '' }));
  }

  protected chars(): Row[] {
    return (this.i()?.['characteristics'] as Row[]) ?? [];
  }

  protected editable(): boolean {
    const s = this.i()?.['status'];
    return s === 'SAMPLED' || s === 'MEASURED';
  }

  act(action: string): void {
    this.api.post<Row>(`quality/inspections/${this.id()}/${action}`).subscribe({ next: (i) => this.show(i),
      error: (e) => this.notify.error(e) });
  }

  record(): void {
    const results = this.chars().map((c, n) => ({ characteristicId: c['id'],
      value: c['kind'] === 'ATTRIBUTE' ? null : this.entries[n].value,
      attributeOk: c['kind'] === 'ATTRIBUTE' ? (this.entries[n].ok === '' ? null : this.entries[n].ok === 'true') : null,
      instrumentId: this.entries[n].instrument || null, reagentLot: this.entries[n].reagent || null }))
      .filter((r) => r.value !== null || r.attributeOk !== null);
    this.api.post<Row>(`quality/inspections/${this.id()}/results`, results).subscribe({ next: (i) => this.show(i),
      error: (e) => this.notify.error(e) });
  }

  decide(accept: boolean): void {
    this.api.post<Row>(`quality/inspections/${this.id()}/decision`, { accept, comment: this.comment || null }).subscribe({
      next: (i) => this.show(i), error: (e) => this.notify.error(e) });
  }

  derogate(): void {
    this.api.post<Row>(`quality/inspections/${this.id()}/derogation`, { reason: this.comment }).subscribe({
      next: (i) => this.show(i), error: (e) => this.notify.error(e) });
  }

  declareNc(): void {
    const i = this.i();
    this.api.post<Row>(`quality/companies/${i?.['company_id']}/nonconformities`, { source: 'INSPECTION',
      sourceRef: i?.['number'], lotId: i?.['lot_id'], title: `Contrôle non conforme — lot ${i?.['lot_number']}`,
      description: this.comment || null, severity: 'MAJOR' }).subscribe({
      next: (nc) => this.router.navigate(['/quality/nonconformities', nc['id']]), error: (e) => this.notify.error(e) });
  }
}
