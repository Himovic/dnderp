import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { HR_TABS, Row } from './hr.routes';

/** Employee files: search and creation (within the headcount plan and the grid). */
@Component({
  selector: 'erp-employees',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="hr" prefix="hrm" [tabs]="tabs" />
    <erp-page-header [title]="'hrm.employees' | translate" icon="groups" [subtitle]="'hrm.employeesHint' | translate" />
    <section class="erp-card row">
      <input [ngModel]="q()" (ngModelChange)="q.set($event)" [placeholder]="'common.search' | translate" data-testid="emp-search" />
    </section>
    <section class="erp-card row">
      <input [(ngModel)]="f.matricule" [placeholder]="'hrm.matricule' | translate" data-testid="emp-matricule" />
      <input [(ngModel)]="f.firstName" [placeholder]="'hrm.firstName' | translate" data-testid="emp-first" />
      <input [(ngModel)]="f.lastName" [placeholder]="'hrm.lastName' | translate" data-testid="emp-last" />
      <select [(ngModel)]="f.positionId" data-testid="emp-position">
        @for (p of positions(); track p['id']) { <option [value]="p['id']">{{ p['code'] }} — {{ p['title'] }}</option> }
      </select>
      <input type="number" [(ngModel)]="f.baseSalary" [placeholder]="'hrm.salary' | translate" data-testid="emp-salary" />
      <select [(ngModel)]="f.contractType"><option>CDI</option><option>CDD</option><option>APPRENTI</option><option>STAGE</option></select>
      <input type="date" [(ngModel)]="f.hireDate" data-testid="emp-hire" />
      <input [(ngModel)]="f.username" [placeholder]="'hrm.account' | translate" />
      <button mat-flat-button (click)="create()" data-testid="emp-create"><mat-icon>person_add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="emp-table" (rowClick)="open($event)" />
    }
  `,
  styles: QUA_STYLES,
})
export class Employees {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = HR_TABS;
  protected readonly positions = signal<Row[]>([]);
  protected readonly q = signal('');
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.q()}`);
  protected f: { matricule?: string; firstName?: string; lastName?: string; positionId?: string; baseSalary?: number;
    contractType: string; hireDate: string; username?: string } = { contractType: 'CDI', hireDate: new Date().toISOString().slice(0, 10) };
  protected readonly columns: Column<Row>[] = [
    { key: 'matricule', label: 'hrm.matricule', value: (r) => r['matricule'] as string },
    { key: 'name', label: 'field.name', value: (r) => `${r['last_name']} ${r['first_name']}` },
    { key: 'position', label: 'hrm.position', value: (r) => r['position_title'] as string },
    { key: 'unit', label: 'hrm.unit', value: (r) => r['org_unit_code'] as string },
    { key: 'hire', label: 'hrm.hireDate', value: (r) => r['hire_date'] as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('hrm.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) => this.api.get<Page<Row>>(`hr/companies/${this.company.current()?.id}/employees`,
    { page: r.page, size: r.size, q: this.q() });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row>(`hr/companies/${c.id}/organisation`).subscribe({
          next: (o) => this.positions.set(o['positions'] as Row[]), error: () => undefined }));
      }
    });
  }

  create(): void {
    this.api.post<Row>(`hr/companies/${this.company.current()?.id}/employees`, { ...this.f, username: this.f['username'] || null })
      .subscribe({ next: (e) => this.open(e), error: (e) => this.notify.error(e) });
  }

  open(r: Row): void {
    this.router.navigate(['/hr/employees', r['id']]);
  }
}
