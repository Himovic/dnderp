import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { HR_TABS, Row } from './hr.routes';

/**
 * Employee file: administrative file and documents, payroll entry (PCI 1), career history, skills and gaps
 * (SCE-035), leave balance and absences, exit with discharge and access revocation (PCI 5).
 */
@Component({
  selector: 'erp-employee-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="hr" prefix="hrm" [tabs]="tabs" />
    @if (e(); as e) {
      <erp-page-header [title]="e['matricule'] + ' — ' + e['first_name'] + ' ' + e['last_name']" icon="badge"
        [subtitle]="e['position_title'] + ' · ' + e['org_unit_name'] + ' · ' + e['grade_code']">
        <erp-status data-testid="emp-status" [status]="e['status']" [label]="'hrm.status.' + e['status'] | translate" />
      </erp-page-header>
      <div class="facts">
        <div class="erp-card"><span>{{ 'hrm.salary' | translate }}</span><strong data-testid="emp-salary-view">{{ money(e['base_salary']) }}</strong></div>
        <div class="erp-card"><span>{{ 'hrm.contract' | translate }}</span><strong>{{ e['contract_type'] }} · {{ e['hire_date'] }}</strong></div>
        <div class="erp-card"><span>CNAS</span><strong>{{ e['cnas_number'] ?? '—' }}</strong></div>
        <div class="erp-card"><span>{{ 'hrm.account' | translate }}</span><strong>{{ e['username'] ?? '—' }}</strong></div>
        @if (balance(); as b) {
          <div class="erp-card"><span>{{ 'hrm.leaveAvailable' | translate }}</span><strong data-testid="emp-leave">{{ b['available'] }} j</strong></div>
        }
      </div>
      @if (e['status'] === 'DRAFT') {
        <section class="erp-card row">
          <input [(ngModel)]="cnas" placeholder="N° CNAS" data-testid="emp-cnas" />
          <input [(ngModel)]="rib" placeholder="RIB" data-testid="emp-rib" />
          <input [(ngModel)]="username" [placeholder]="'hrm.account' | translate" />
          <button mat-stroked-button (click)="saveFile()" data-testid="emp-file-save">{{ 'common.save' | translate }}</button>
          <button mat-flat-button (click)="post('integration', {})" data-testid="emp-integrate"><mat-icon>how_to_reg</mat-icon>{{ 'hrm.integrate' | translate }}</button>
        </section>
      }
      <h2>{{ 'hrm.documents' | translate }}</h2>
      <ul data-testid="emp-docs">@for (d of list('documents'); track d['id']) { <li>{{ d['docType'] ?? d['doc_type'] }} — {{ d['title'] }}</li> }</ul>
      <section class="erp-card row">
        <select [(ngModel)]="docType" data-testid="emp-doc-type">
          @for (t of docTypes; track t) { <option [value]="t">{{ 'hrm.doc.' + t | translate }}</option> }
        </select>
        <input type="file" (change)="upload($event)" data-testid="emp-doc-file" />
      </section>
      <h2>{{ 'hrm.skills' | translate }}</h2>
      <table class="lines" data-testid="emp-gaps">
        <tr><th>{{ 'hrm.skill' | translate }}</th><th>{{ 'hrm.required' | translate }}</th><th>{{ 'hrm.level' | translate }}</th><th>{{ 'hrm.gap' | translate }}</th><th>{{ 'hrm.expires' | translate }}</th></tr>
        @for (g of gaps(); track g['skill_id']) {
          <tr [class.ko]="$any(g['gap']) > 0"><td>{{ g['code'] }} — {{ g['name'] }}</td><td>{{ g['required_level'] }}</td><td>{{ g['level'] }}</td>
            <td>{{ g['gap'] }}</td><td>{{ g['expires_on'] ?? '' }}</td></tr>
        }
      </table>
      <h2>{{ 'hrm.career' | translate }}</h2>
      <table class="lines" data-testid="emp-events">
        @for (v of list('events'); track v['id']) {
          <tr><td>{{ v['effective_date'] }}</td><td>{{ v['kind'] }}</td><td>{{ v['before_value'] ?? '' }}</td><td>{{ v['after_value'] ?? '' }}</td><td>{{ v['comment'] ?? '' }}</td></tr>
        }
      </table>
      @if (e['status'] === 'ACTIVE') {
        <h2>{{ 'hrm.absence' | translate }}</h2>
        <section class="erp-card row">
          <select [(ngModel)]="absKind"><option value="SICK">{{ 'hrm.abs.SICK' | translate }}</option><option value="UNJUSTIFIED">{{ 'hrm.abs.UNJUSTIFIED' | translate }}</option>
            <option value="AUTHORIZED">{{ 'hrm.abs.AUTHORIZED' | translate }}</option><option value="ACCIDENT">{{ 'hrm.abs.ACCIDENT' | translate }}</option></select>
          <input type="date" [(ngModel)]="absStart" /><input type="date" [(ngModel)]="absEnd" />
          <button mat-stroked-button (click)="absence()">{{ 'common.save' | translate }}</button>
        </section>
        <h2>{{ 'hrm.exit' | translate }}</h2>
        <section class="erp-card row">
          <input type="date" [(ngModel)]="exitDate" data-testid="exit-date" />
          <select [(ngModel)]="exitReason" data-testid="exit-reason">
            @for (r of reasons; track r) { <option [value]="r">{{ 'hrm.reason.' + r | translate }}</option> }
          </select>
          <input type="number" [(ngModel)]="leaveDays" [placeholder]="'hrm.leaveDays' | translate" />
          <button mat-stroked-button (click)="post('exit', { exitDate, reason: exitReason, leaveDays })" data-testid="exit-start">{{ 'hrm.startExit' | translate }}</button>
        </section>
      }
      @if (e['exit']; as x) {
        <div class="facts" data-testid="exit-stc">
          <div class="erp-card"><span>{{ 'hrm.stc' | translate }}</span><strong>{{ money($any(x)['total']) }}</strong></div>
          <div class="erp-card"><span>{{ 'hrm.accessRevoked' | translate }}</span><strong>{{ $any(x)['access_revoked_by'] ?? '—' }}</strong></div>
        </div>
        @if ($any(x)['status'] === 'OPEN') {
          <section class="erp-card row">
            <label><input type="checkbox" [(ngModel)]="it" /> {{ 'hrm.itReturned' | translate }}</label>
            <label><input type="checkbox" [(ngModel)]="badge" /> {{ 'hrm.badgeReturned' | translate }}</label>
            <label><input type="checkbox" [(ngModel)]="vehicle" /> {{ 'hrm.vehicleReturned' | translate }}</label>
            <label><input type="checkbox" [(ngModel)]="signed" /> {{ 'hrm.dischargeSigned' | translate }}</label>
            <button mat-stroked-button (click)="post('discharge', { itReturned: it, badgeReturned: badge, vehicleReturned: vehicle, signed })">{{ 'common.save' | translate }}</button>
            <button mat-stroked-button (click)="post('access-revocation', {})" data-testid="exit-revoke">{{ 'hrm.revoke' | translate }}</button>
            <button mat-flat-button (click)="post('exit/close', {})" data-testid="exit-close">{{ 'hrm.closeExit' | translate }}</button>
          </section>
        }
      }
    }
  `,
  styles: QUA_STYLES,
})
export class EmployeeDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = HR_TABS;
  protected readonly money = amount;
  protected readonly docTypes = ['DIPLOMA', 'MEDICAL_FITNESS', 'CNAS_AFFILIATION', 'CONTRACT', 'OTHER'];
  protected readonly reasons = ['RESIGNATION', 'END_OF_CONTRACT', 'DISMISSAL', 'RETIREMENT', 'MUTUAL'];
  protected readonly e = signal<Row | null>(null);
  protected readonly gaps = signal<Row[]>([]);
  protected readonly balance = signal<Row | null>(null);
  protected cnas = '';
  protected rib = '';
  protected username = '';
  protected docType = 'DIPLOMA';
  protected absKind = 'SICK';
  protected absStart = new Date().toISOString().slice(0, 10);
  protected absEnd = new Date().toISOString().slice(0, 10);
  protected exitDate = new Date().toISOString().slice(0, 10);
  protected exitReason = 'RESIGNATION';
  protected leaveDays: number | null = 0;
  protected it = false;
  protected badge = false;
  protected vehicle = false;
  protected signed = false;

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  private load(id: string): void {
    this.api.get<Row>(`hr/employees/${id}`).subscribe({ next: (e) => this.e.set(e), error: (err) => this.notify.error(err) });
    this.api.get<Row[]>(`hr/employees/${id}/gaps`).subscribe({ next: (g) => this.gaps.set(g), error: () => undefined });
    this.api.get<Row>(`hr/employees/${id}/leave`).subscribe({ next: (l) => this.balance.set(l['balance'] as Row), error: () => undefined });
  }

  protected list(key: string): Row[] {
    return (this.e()?.[key] as Row[]) ?? [];
  }

  post(action: string, body: Row): void {
    this.api.post<Row>(`hr/employees/${this.id()}/${action}`, body).subscribe({
      next: () => this.load(this.id()), error: (err) => this.notify.error(err) });
  }

  saveFile(): void {
    this.post('file', { cnasNumber: this.cnas || null, bankRib: this.rib || null, username: this.username || null });
  }

  absence(): void {
    this.post('absences', { kind: this.absKind, start: this.absStart, end: this.absEnd, comment: null });
  }

  upload(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) {
      return;
    }
    const form = new FormData();
    form.append('docType', this.docType);
    form.append('title', file.name);
    form.append('file', file);
    this.api.postForm(`hr/employees/${this.id()}/documents`, form).subscribe({ next: () => this.load(this.id()),
      error: (err) => this.notify.error(err) });
  }
}
