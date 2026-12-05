import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { HR_TABS, Row } from './hr.routes';

/** Hiring requests (PCI 0): headcount plan and grid; decided by HR, never by the requester. */
@Component({
  selector: 'erp-hiring',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="hr" prefix="hrm" [tabs]="tabs" />
    <erp-page-header [title]="'hrm.hiring' | translate" icon="person_add" [subtitle]="'hrm.hiringHint' | translate" />
    <section class="erp-card row">
      <select [(ngModel)]="positionId" data-testid="hire-position">
        @for (p of positions(); track p['id']) { <option [value]="p['id']">{{ p['code'] }} — {{ p['title'] }} ({{ p['filled'] }}/{{ p['headcount_budget'] }})</option> }
      </select>
      <input [(ngModel)]="candidate" [placeholder]="'hrm.candidate' | translate" data-testid="hire-candidate" />
      <input type="number" [(ngModel)]="salary" [placeholder]="'hrm.salary' | translate" data-testid="hire-salary" />
      <input type="date" [(ngModel)]="start" />
      <input class="grow" [(ngModel)]="justification" [placeholder]="'hrm.justification' | translate" data-testid="hire-justification" />
      <button mat-flat-button (click)="request()" data-testid="hire-request"><mat-icon>send</mat-icon>{{ 'hrm.requestHire' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="hire-table" (rowClick)="selected.set($event)" />
    }
    @if (selected(); as s) {
      @if (s['status'] === 'SUBMITTED') {
        <section class="erp-card row" data-testid="hire-decision">
          <strong>{{ s['number'] }} — {{ s['candidate_name'] }}</strong>
          <input [(ngModel)]="matricule" [placeholder]="'hrm.matricule' | translate" data-testid="hire-matricule" />
          <input class="grow" [(ngModel)]="comment" [placeholder]="'qua.comment' | translate" data-testid="hire-comment" />
          <button mat-flat-button (click)="decide(s, true)" data-testid="hire-approve">{{ 'qua.accept' | translate }}</button>
          <button mat-stroked-button (click)="decide(s, false)">{{ 'qua.reject' | translate }}</button>
        </section>
      }
    }
  `,
  styles: QUA_STYLES,
})
export class Hiring {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = HR_TABS;
  protected readonly positions = signal<Row[]>([]);
  protected readonly selected = signal<Row | null>(null);
  protected readonly reload = signal(0);
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.reload()}`);
  protected positionId = '';
  protected candidate = '';
  protected salary: number | null = null;
  protected start = new Date().toISOString().slice(0, 10);
  protected justification = '';
  protected matricule = '';
  protected comment = '';
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'candidate', label: 'hrm.candidate', value: (r) => r['candidate_name'] as string },
    { key: 'position', label: 'hrm.position', value: (r) => r['position_title'] as string },
    { key: 'salary', label: 'hrm.salary', value: (r) => `${r['proposed_salary']}${r['out_of_grid'] ? ' ⚠' : ''}` },
    { key: 'by', label: 'hrm.requestedBy', value: (r) => r['requested_by'] as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('hrm.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) => this.api.get<Page<Row>>(`hr/companies/${this.company.current()?.id}/hiring`,
    { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row>(`hr/companies/${c.id}/organisation`).subscribe({
          next: (o) => {
            this.positions.set(o['positions'] as Row[]);
            this.positionId ||= (this.positions()[0]?.['id'] as string) ?? '';
          },
          error: () => undefined }));
      }
    });
  }

  request(): void {
    this.api.post(`hr/companies/${this.company.current()?.id}/hiring`, { positionId: this.positionId,
      candidateName: this.candidate, proposedSalary: this.salary, contractType: 'CDI', startDate: this.start,
      justification: this.justification }).subscribe({ next: () => this.reload.update((v) => v + 1),
      error: (e) => this.notify.error(e) });
  }

  decide(s: Row, approve: boolean): void {
    this.api.post<Row>(`hr/hiring/${s['id']}/decision`, { approve, comment: this.comment || null,
      matricule: this.matricule || null }).subscribe({
      next: (r) => {
        this.selected.set(r);
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e) });
  }
}
