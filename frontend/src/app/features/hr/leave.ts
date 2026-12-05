import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { HR_TABS, Row } from './hr.routes';

/** Leave (SCE-033): my balance and requests, requests to decide as manager, year-end carry-over. */
@Component({
  selector: 'erp-leave',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="hr" prefix="hrm" [tabs]="tabs" />
    <erp-page-header [title]="'hrm.leave' | translate" icon="beach_access" [subtitle]="'hrm.leaveHint' | translate" />
    @if (me(); as m) {
      <div class="facts" data-testid="my-balance">
        <div class="erp-card"><span>{{ 'hrm.acquired' | translate }}</span><strong>{{ $any(m['balance'])['acquired'] }}</strong></div>
        <div class="erp-card"><span>{{ 'hrm.carried' | translate }}</span><strong>{{ $any(m['balance'])['carried'] }}</strong></div>
        <div class="erp-card"><span>{{ 'hrm.taken' | translate }}</span><strong data-testid="my-taken">{{ $any(m['balance'])['taken'] }}</strong></div>
        <div class="erp-card"><span>{{ 'hrm.leaveAvailable' | translate }}</span><strong data-testid="my-available">{{ $any(m['balance'])['available'] }}</strong></div>
      </div>
      <section class="erp-card row">
        <select [(ngModel)]="type" data-testid="leave-type">
          <option value="ANNUAL">{{ 'hrm.lt.ANNUAL' | translate }}</option><option value="EXCEPTIONAL">{{ 'hrm.lt.EXCEPTIONAL' | translate }}</option>
          <option value="UNPAID">{{ 'hrm.lt.UNPAID' | translate }}</option>
        </select>
        <input type="date" [(ngModel)]="start" data-testid="leave-start" />
        <input type="date" [(ngModel)]="end" data-testid="leave-end" />
        <input class="grow" [(ngModel)]="reason" [placeholder]="'qua.reason' | translate" />
        <button mat-flat-button (click)="request(m)" data-testid="leave-request"><mat-icon>send</mat-icon>{{ 'hrm.requestLeave' | translate }}</button>
      </section>
      <table class="lines" data-testid="my-requests">
        @for (r of $any(m['requests']); track r['id']) {
          <tr data-testid="my-request"><td>{{ 'hrm.lt.' + r['leave_type'] | translate }}</td><td>{{ r['start_date'] }} → {{ r['end_date'] }}</td><td>{{ r['days'] }} j</td>
            <td><erp-status [status]="r['status']" [label]="'hrm.status.' + r['status'] | translate" /></td><td>{{ r['decided_by'] ?? '' }}</td></tr>
        }
      </table>
    }
    @if (toDecide().length) {
      <h2>{{ 'hrm.toDecide' | translate }}</h2>
      <table class="lines" data-testid="leave-to-decide">
        @for (r of toDecide(); track r['id']; let n = $index) {
          <tr data-testid="leave-pending"><td>{{ r['matricule'] }} {{ r['first_name'] }} {{ r['last_name'] }}</td><td>{{ 'hrm.lt.' + r['leave_type'] | translate }}</td>
            <td>{{ r['start_date'] }} → {{ r['end_date'] }}</td><td>{{ r['days'] }} j</td>
            <td><button mat-flat-button (click)="decide(r, true)" [attr.data-testid]="'leave-approve-' + n">{{ 'qua.accept' | translate }}</button>
              <button mat-stroked-button (click)="decide(r, false)">{{ 'qua.reject' | translate }}</button></td></tr>
        }
      </table>
    }
    <h2>{{ 'hrm.closeYear' | translate }}</h2>
    <section class="erp-card row">
      <input type="number" [(ngModel)]="year" data-testid="close-year" />
      <button mat-stroked-button (click)="closeYear()" data-testid="close-year-run"><mat-icon>event_repeat</mat-icon>{{ 'hrm.carryOver' | translate }}</button>
    </section>
  `,
  styles: QUA_STYLES,
})
export class Leave {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = HR_TABS;
  protected readonly me = signal<Row | null>(null);
  protected readonly toDecide = signal<Row[]>([]);
  protected type = 'ANNUAL';
  protected start = new Date().toISOString().slice(0, 10);
  protected end = new Date().toISOString().slice(0, 10);
  protected reason = '';
  protected year = new Date().getFullYear() - 1;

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
    this.api.get<Row>(`hr/companies/${c}/me`).subscribe({ next: (m) => this.me.set(m), error: () => this.me.set(null) });
    this.api.get<Row[]>(`hr/companies/${c}/leave/to-decide`).subscribe({ next: (r) => this.toDecide.set(r), error: () => undefined });
  }

  request(m: Row): void {
    this.api.post(`hr/employees/${m['id']}/leave`, { type: this.type, start: this.start, end: this.end,
      reason: this.reason || null }).subscribe({ next: () => this.load(), error: (e) => this.notify.error(e) });
  }

  decide(r: Row, approve: boolean): void {
    this.api.post(`hr/leave/${r['id']}/decision`, { approve, comment: null }).subscribe({ next: () => this.load(),
      error: (e) => this.notify.error(e) });
  }

  closeYear(): void {
    this.api.post<Row>(`hr/companies/${this.company.current()?.id}/leave/close-year?year=${this.year}`).subscribe({
      next: () => this.notify.ok('hrm.carried'), error: (e) => this.notify.error(e) });
  }
}
