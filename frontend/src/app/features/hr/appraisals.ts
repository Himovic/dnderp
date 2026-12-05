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

/** Annual appraisals (PCI 4): manager scores, HR calibration, raise envelope validated outside the evaluators. */
@Component({
  selector: 'erp-appraisals',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="hr" prefix="hrm" [tabs]="tabs" />
    <erp-page-header [title]="'hrm.appraisals' | translate" icon="star_rate" [subtitle]="'hrm.appraisalsHint' | translate" />
    <section class="erp-card row">
      <input type="number" [(ngModel)]="year" />
      <button mat-stroked-button (click)="openCampaign()"><mat-icon>add</mat-icon>{{ 'hrm.openCampaign' | translate }}</button>
      @for (c of campaigns(); track c['id']) {
        <button mat-button (click)="load(c['id'] + '')">{{ c['year'] }} ({{ 'hrm.status.' + c['status'] | translate }})</button>
      }
    </section>
    @if (c(); as c) {
      <h2>{{ c['year'] }} <erp-status [status]="c['status']" [label]="'hrm.status.' + c['status'] | translate" /></h2>
      @if (c['status'] === 'OPEN') {
        <section class="erp-card row">
          <input [(ngModel)]="matricule" [placeholder]="'hrm.matricule' | translate" />
          <input type="number" min="1" max="5" [(ngModel)]="score" [placeholder]="'hrm.score' | translate" />
          <input type="number" [(ngModel)]="raise" [placeholder]="'hrm.raise' | translate" />
          <input class="grow" [(ngModel)]="comment" [placeholder]="'qua.comment' | translate" />
          <button mat-stroked-button (click)="evaluate(c)">{{ 'hrm.evaluate' | translate }}</button>
        </section>
      }
      <table class="lines" data-testid="evaluations">
        <tr><th>{{ 'hrm.matricule' | translate }}</th><th>{{ 'hrm.evaluator' | translate }}</th><th>{{ 'hrm.score' | translate }}</th>
          <th>{{ 'hrm.calibrated' | translate }}</th><th>{{ 'hrm.raise' | translate }}</th></tr>
        @for (v of $any(c['evaluations']); track v['id']; let i = $index) {
          <tr><td>{{ v['matricule'] }} {{ v['last_name'] }}</td><td>{{ v['evaluator'] }}</td><td>{{ v['score'] }}</td>
            <td>@if (c['status'] === 'OPEN') { <input type="number" min="1" max="5" [(ngModel)]="calib[$any(v['employee_id'])]" /> } @else { {{ v['calibrated_score'] }} }</td>
            <td>{{ v['proposed_raise'] }}</td></tr>
        }
      </table>
      @if (c['status'] === 'OPEN') { <button mat-stroked-button (click)="calibrate(c)">{{ 'hrm.calibrate' | translate }}</button> }
      @if (c['status'] === 'CALIBRATED') {
        <section class="erp-card row"><input type="number" [(ngModel)]="envelope" [placeholder]="'hrm.envelope' | translate" />
          <button mat-flat-button (click)="validateEnvelope(c)">{{ 'hrm.validateEnvelope' | translate }}</button></section>
      }
    }
  `,
  styles: QUA_STYLES,
})
export class Appraisals {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = HR_TABS;
  protected readonly campaigns = signal<Row[]>([]);
  protected readonly c = signal<Row | null>(null);
  protected year = new Date().getFullYear();
  protected matricule = '';
  protected score: number | null = 3;
  protected raise: number | null = 0;
  protected comment = '';
  protected envelope: number | null = null;
  protected calib: Record<string, number> = {};

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.list());
      }
    });
  }

  private list(): void {
    this.api.get<Row[]>(`hr/companies/${this.company.current()?.id}/campaigns`).subscribe({ next: (c) => this.campaigns.set(c),
      error: () => undefined });
  }

  load(id: string): void {
    this.api.get<Row>(`hr/campaigns/${id}`).subscribe({ next: (c) => this.c.set(c), error: (e) => this.notify.error(e) });
  }

  openCampaign(): void {
    this.api.post<Row>(`hr/companies/${this.company.current()?.id}/campaigns?year=${this.year}`).subscribe({
      next: (c) => {
        this.c.set(c);
        this.list();
      }, error: (e) => this.notify.error(e) });
  }

  evaluate(c: Row): void {
    this.api.get<Page<Row>>(`hr/companies/${this.company.current()?.id}/employees`, { q: this.matricule, size: 5 }).subscribe({
      next: (p) => {
        const e = p.content.find((x) => x['matricule'] === this.matricule);
        this.api.post<Row>(`hr/campaigns/${c['id']}/evaluations`, { employeeId: e?.['id'], score: this.score,
          comment: this.comment || null, proposedRaise: this.raise }).subscribe({ next: (x) => this.c.set(x),
          error: (err) => this.notify.error(err) });
      }, error: (err) => this.notify.error(err) });
  }

  calibrate(c: Row): void {
    this.api.post<Row>(`hr/campaigns/${c['id']}/calibration`, this.calib).subscribe({ next: (x) => this.c.set(x),
      error: (e) => this.notify.error(e) });
  }

  validateEnvelope(c: Row): void {
    this.api.post<Row>(`hr/campaigns/${c['id']}/envelope?amount=${this.envelope}`).subscribe({ next: (x) => this.c.set(x),
      error: (e) => this.notify.error(e) });
  }
}
