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
import { QUA_STYLES } from '../quality/quality.routes';
import { HR_TABS, Row } from './hr.routes';

/** Training (SCE-034): needs, sessions, attendance and evaluations, provider payment (PCI 3). */
@Component({
  selector: 'erp-training',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="hr" prefix="hrm" [tabs]="tabs" />
    <erp-page-header [title]="'hrm.training' | translate" icon="school" [subtitle]="'hrm.trainingHint' | translate" />
    <h2>{{ 'hrm.needs' | translate }}</h2>
    <section class="erp-card row">
      <input [(ngModel)]="needMatricule" [placeholder]="'hrm.matricule' | translate" data-testid="need-matricule" />
      <input class="grow" [(ngModel)]="needReason" [placeholder]="'qua.reason' | translate" data-testid="need-reason" />
      <button mat-stroked-button (click)="addNeed()" data-testid="need-add"><mat-icon>add</mat-icon>{{ 'hrm.addNeed' | translate }}</button>
    </section>
    <table class="lines" data-testid="needs">
      @for (n of needs(); track n['id']; let i = $index) {
        <tr data-testid="need-row"><td><input type="checkbox" [(ngModel)]="pick[i]" [attr.data-testid]="'need-pick-' + i" /></td>
          <td>{{ n['matricule'] }} {{ n['first_name'] }} {{ n['last_name'] }}</td><td>{{ n['reason'] }}</td><td>{{ n['status'] }}</td></tr>
      }
    </table>
    <section class="erp-card row">
      <input class="grow" [(ngModel)]="title" [placeholder]="'hrm.sessionTitle' | translate" data-testid="session-title" />
      <input type="date" [(ngModel)]="start" /><input type="number" [(ngModel)]="hours" [placeholder]="'mnt.hours' | translate" data-testid="session-hours" />
      <input type="number" [(ngModel)]="cost" [placeholder]="'hrm.cost' | translate" data-testid="session-cost" />
      <button mat-flat-button (click)="plan()" data-testid="session-plan"><mat-icon>event</mat-icon>{{ 'hrm.planSession' | translate }}</button>
    </section>
    <h2>{{ 'hrm.sessions' | translate }}</h2>
    <table class="lines" data-testid="sessions">
      @for (s of sessions(); track s['id']) {
        <tr data-testid="session-row" (click)="open(s)" class="clickable"><td>{{ s['number'] }}</td><td>{{ s['title'] }}</td><td>{{ s['start_date'] }}</td>
          <td>{{ s['hours'] }} h</td><td>{{ s['cost'] }}</td><td><erp-status [status]="s['status']" [label]="'hrm.status.' + s['status'] | translate" /></td></tr>
      }
    </table>
    @if (session(); as s) {
      <h2>{{ s['number'] }} — {{ s['title'] }}</h2>
      <table class="lines" data-testid="trainees">
        @for (t of $any(s['trainees']); track t['employee_id']; let i = $index) {
          <tr><td>{{ t['matricule'] }} {{ t['first_name'] }} {{ t['last_name'] }}</td><td>{{ t['attended'] === null ? '—' : t['attended'] ? '✓' : '✗' }}</td>
            <td>{{ t['hot_score'] ?? '' }}</td><td>{{ t['cold_score'] ?? '' }}</td>
            <td>@if (s['status'] === 'PLANNED') { <button mat-stroked-button (click)="attend(s, t, true)" [attr.data-testid]="'attend-' + i">{{ 'hrm.present' | translate }}</button>
              <button mat-button (click)="attend(s, t, false)">{{ 'hrm.absent' | translate }}</button> }</td></tr>
        }
      </table>
      <ul>@for (d of $any(s['documents']); track d['id']) { <li>{{ d['title'] }}</li> }</ul>
      @if (s['status'] === 'DONE') {
        <section class="erp-card row">
          <span>{{ 'hrm.attendanceSheet' | translate }}</span><input type="file" (change)="sheet(s, $event)" data-testid="session-sheet" />
          <button mat-flat-button (click)="pay(s)" data-testid="session-pay"><mat-icon>payments</mat-icon>{{ 'hrm.validatePayment' | translate }}</button>
        </section>
      }
    }
  `,
  styles: QUA_STYLES + ` .clickable { cursor: pointer; }`,
})
export class Training {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = HR_TABS;
  protected readonly needs = signal<Row[]>([]);
  protected readonly sessions = signal<Row[]>([]);
  protected readonly session = signal<Row | null>(null);
  protected pick: boolean[] = [];
  protected needMatricule = '';
  protected needReason = '';
  protected title = '';
  protected start = new Date().toISOString().slice(0, 10);
  protected hours: number | null = 7;
  protected cost: number | null = 0;

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    this.api.get<Row>(`hr/companies/${this.company.current()?.id}/training`).subscribe({
      next: (t) => {
        this.needs.set(t['needs'] as Row[]);
        this.sessions.set(t['sessions'] as Row[]);
        this.pick = [];
      },
      error: (e) => this.notify.error(e) });
  }

  addNeed(): void {
    this.api.get<Page<Row>>(`hr/companies/${this.company.current()?.id}/employees`, { q: this.needMatricule, size: 5 }).subscribe({
      next: (p) => {
        const e = p.content.find((x) => x['matricule'] === this.needMatricule);
        if (!e) {
          this.notify.error({ error: { code: 'NOT_FOUND' } });
          return;
        }
        this.api.post('hr/training-needs', { employeeId: e['id'], skillId: null, reason: this.needReason }).subscribe({
          next: () => this.load(), error: (err) => this.notify.error(err) });
      },
      error: (err) => this.notify.error(err) });
  }

  plan(): void {
    const needs = this.needs().filter((_, i) => this.pick[i]).map((n) => n['id']);
    this.api.post<Row>(`hr/companies/${this.company.current()?.id}/training-sessions`, { title: this.title, skillId: null,
      providerId: null, start: this.start, end: this.start, hours: this.hours, cost: this.cost, needs }).subscribe({
      next: (s) => {
        this.session.set(s);
        this.load();
      },
      error: (e) => this.notify.error(e) });
  }

  open(s: Row): void {
    this.api.get<Row>(`hr/training-sessions/${s['id']}`).subscribe({ next: (x) => this.session.set(x), error: (e) => this.notify.error(e) });
  }

  attend(s: Row, t: Row, attended: boolean): void {
    this.api.post<Row>(`hr/training-sessions/${s['id']}/attendance`, { employeeId: t['employee_id'], attended, hotScore: attended ? 4 : null })
      .subscribe({ next: (x) => {
        this.session.set(x);
        this.load();
      }, error: (e) => this.notify.error(e) });
  }

  sheet(s: Row, event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) {
      return;
    }
    const form = new FormData();
    form.append('docType', 'ATTENDANCE_SHEET');
    form.append('title', file.name);
    form.append('file', file);
    this.api.postForm<Row>(`hr/training-sessions/${s['id']}/documents`, form).subscribe({ next: (x) => this.session.set(x),
      error: (e) => this.notify.error(e) });
  }

  pay(s: Row): void {
    this.api.post<Row>(`hr/training-sessions/${s['id']}/payment`).subscribe({ next: (x) => {
      this.session.set(x);
      this.load();
    }, error: (e) => this.notify.error(e) });
  }
}
