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
import { MNT_TABS, Row } from './maintenance.routes';

/** Intervention requests (PCI 0): qualified anomaly and criticality; turned into a work order by maintenance. */
@Component({
  selector: 'erp-mnt-requests',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="maintenance" prefix="mnt" [tabs]="tabs" />
    <erp-page-header [title]="'mnt.requests' | translate" icon="report_problem" [subtitle]="'mnt.requestsHint' | translate" />
    <section class="erp-card row">
      <select [(ngModel)]="equipment" data-testid="di-equipment">
        @for (e of equipments(); track e['id']) { <option [value]="e['id']">{{ e['code'] }} — {{ e['name'] }}</option> }
      </select>
      <select [(ngModel)]="criticality" data-testid="di-criticality">
        @for (c of criticalities; track c) { <option [value]="c">{{ 'mnt.crit.' + c | translate }}</option> }
      </select>
      <input class="grow" [(ngModel)]="description" [placeholder]="'mnt.anomaly' | translate" data-testid="di-description" />
      <label><input type="checkbox" [(ngModel)]="down" data-testid="di-down" /> {{ 'mnt.equipmentDown' | translate }}</label>
      <button mat-flat-button (click)="create()" data-testid="di-create"><mat-icon>add_alert</mat-icon>{{ 'mnt.newRequest' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="di-table" (rowClick)="select($event)" />
    }
    @if (selected(); as s) {
      <section class="erp-card row" data-testid="di-actions">
        <strong>{{ s['number'] }}</strong> {{ s['description'] }}
        @if (s['status'] === 'OPEN') {
          <button mat-flat-button (click)="convert(s)" data-testid="di-convert"><mat-icon>engineering</mat-icon>{{ 'mnt.convert' | translate }}</button>
        } @else if (s['workorder_id']) {
          <button mat-stroked-button (click)="open(s['workorder_id'] + '')">{{ 'mnt.openWorkorder' | translate }}</button>
        }
      </section>
    }
  `,
  styles: QUA_STYLES,
})
export class Requests {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = MNT_TABS;
  protected readonly criticalities = ['SAFETY', 'STOP', 'DEGRADED'];
  protected readonly equipments = signal<Row[]>([]);
  protected readonly selected = signal<Row | null>(null);
  protected readonly reload = signal(0);
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.reload()}`);
  protected equipment = '';
  protected criticality = 'STOP';
  protected description = '';
  protected down = true;
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'equipment', label: 'mnt.equipment', value: (r) => `${r['equipment_code']} — ${r['equipment_name']}` },
    { key: 'crit', label: 'mnt.criticality', value: (r) => this.translate.instant('mnt.crit.' + r['criticality']) },
    { key: 'description', label: 'mnt.anomaly', value: (r) => r['description'] as string },
    { key: 'by', label: 'mnt.requestedBy', value: (r) => r['requested_by'] as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('mnt.status.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`maintenance/companies/${this.company.current()?.id}/requests`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`maintenance/companies/${c.id}/equipment`).subscribe({
          next: (e) => {
            this.equipments.set(e.filter((x) => x['kind'] === 'EQUIPMENT' || x['kind'] === 'COMPONENT'));
            this.equipment ||= (this.equipments()[0]?.['id'] as string) ?? '';
          },
          error: () => undefined,
        }));
      }
    });
  }

  create(): void {
    this.api.post(`maintenance/companies/${this.company.current()?.id}/requests`, { equipmentId: this.equipment,
      description: this.description, criticality: this.criticality, equipmentDown: this.down }).subscribe({
      next: () => {
        this.description = '';
        this.notify.ok('mnt.requestCreated');
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }

  select(r: Row): void {
    this.selected.set(r);
  }

  convert(r: Row): void {
    this.api.post<Row>(`maintenance/requests/${r['id']}/convert`).subscribe({ next: (w) => this.open(w['id'] + ''),
      error: (e) => this.notify.error(e) });
  }

  open(id: string): void {
    this.router.navigate(['/maintenance/workorders', id]);
  }
}
