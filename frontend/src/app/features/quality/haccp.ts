import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row } from './quality.routes';

/** HACCP: critical control points, monitoring (deviation → NC), verification by quality, late monitoring. */
@Component({
  selector: 'erp-haccp',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    <erp-page-header [title]="'qua.haccp' | translate" icon="health_and_safety" [subtitle]="'qua.haccpHint' | translate" />
    <table class="lines" data-testid="ccps">
      <tr><th>CCP</th><th>{{ 'qua.step' | translate }}</th><th>{{ 'qua.limits' | translate }}</th><th>{{ 'qua.lastRecord' | translate }}</th>
        <th>{{ 'qua.unverified' | translate }}</th><th>{{ 'field.status' | translate }}</th><th>{{ 'qua.record' | translate }}</th></tr>
      @for (c of ccps(); track c['id']; let n = $index) {
        <tr data-testid="ccp-row" [class.ko]="late().includes(c['id'] + '')">
          <td>{{ c['code'] }}</td><td>{{ c['step'] }} — {{ c['parameter'] }}</td>
          <td>[{{ c['limit_min'] ?? '' }} ; {{ c['limit_max'] ?? '' }}] {{ c['unit'] ?? '' }}</td>
          <td>{{ time(c['last_record']) }}</td>
          <td><button mat-button (click)="records(c)" [attr.data-testid]="'ccp-unverified-' + n">{{ c['unverified'] }}</button></td>
          <td>@if (c['status'] === 'DRAFT') { <button mat-stroked-button (click)="validate(c)">{{ 'qua.validate' | translate }}</button> }
            @else { <erp-status [status]="c['status']" [label]="'qua.status.' + c['status'] | translate" /> }</td>
          <td class="rec">
            <input type="number" [(ngModel)]="value[n]" [attr.data-testid]="'ccp-value-' + n" />
            <input [(ngModel)]="comment[n]" [placeholder]="'qua.correctiveAction' | translate" [attr.data-testid]="'ccp-comment-' + n" />
            <button mat-stroked-button (click)="record(c, n)" [attr.data-testid]="'ccp-record-' + n"><mat-icon>edit_note</mat-icon></button>
          </td>
        </tr>
      }
    </table>
    @if (selected(); as s) {
      <h2>{{ s['code'] }} — {{ 'qua.records' | translate }}</h2>
      <table class="lines" data-testid="ccp-records">
        <tr><th></th><th>{{ 'field.date' | translate }}</th><th>{{ 'qua.result' | translate }}</th><th>{{ 'qua.by' | translate }}</th><th>{{ 'qua.comment' | translate }}</th><th>{{ 'qua.verifiedBy' | translate }}</th></tr>
        @for (r of recs(); track r['id']; let n = $index) {
          <tr data-testid="ccp-record"><td>@if (!r['verified_by']) { <input type="checkbox" [(ngModel)]="pick[n]" [attr.data-testid]="'rec-pick-' + n" /> }</td>
            <td>{{ time(r['recorded_at']) }}</td><td [class.ko]="!r['within_limits']">{{ r['measured_value'] }}</td>
            <td>{{ r['recorded_by'] }}</td><td>{{ r['comment'] ?? '' }}</td><td>{{ r['verified_by'] ?? '' }}</td></tr>
        }
      </table>
      <button mat-flat-button (click)="verify()" data-testid="rec-verify"><mat-icon>task_alt</mat-icon>{{ 'qua.verify' | translate }}</button>
    }
  `,
  styles: QUA_STYLES + ` .rec { display: flex; gap: 6px; } .rec input:nth-child(2) { width: 220px; }`,
})
export class Haccp {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly ccps = signal<Row[]>([]);
  protected readonly late = signal<string[]>([]);
  protected readonly selected = signal<Row | null>(null);
  protected readonly recs = signal<Row[]>([]);
  protected value: (number | null)[] = [];
  protected comment: string[] = [];
  protected pick: boolean[] = [];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    const c = this.company.current()?.id;
    this.api.get<Row[]>(`quality/companies/${c}/ccps`).subscribe({ next: (r) => this.ccps.set(r), error: (e) => this.notify.error(e) });
    this.api.get<Row[]>(`quality/companies/${c}/ccps/late`).subscribe({ next: (r) => this.late.set(r.map((x) => x['id'] + '')),
      error: () => undefined });
  }

  protected time(v: unknown): string {
    return v ? String(v).slice(0, 16).replace('T', ' ') : '—';
  }

  validate(c: Row): void {
    this.api.post(`quality/ccps/${c['id']}/validate`).subscribe({ next: () => this.load(), error: (e) => this.notify.error(e) });
  }

  record(c: Row, n: number): void {
    this.api.post<Row>(`quality/ccps/${c['id']}/records`, { value: this.value[n], comment: this.comment[n] || null }).subscribe({
      next: (r) => {
        this.notify.ok(r['within_limits'] ? 'qua.recorded' : 'qua.deviationRecorded');
        this.value[n] = null;
        this.comment[n] = '';
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }

  records(c: Row): void {
    this.selected.set(c);
    this.pick = [];
    this.api.get<Page<Row>>(`quality/ccps/${c['id']}/records`, { size: 100 }).subscribe({
      next: (p) => this.recs.set(p.content), error: (e) => this.notify.error(e) });
  }

  verify(): void {
    const ids = this.recs().filter((_, n) => this.pick[n]).map((r) => r['id']);
    this.api.post<Row>('quality/haccp-records/verification', ids).subscribe({
      next: () => {
        const s = this.selected();
        if (s) {
          this.records(s);
        }
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }
}
