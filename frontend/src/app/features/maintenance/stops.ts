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
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { MNT_TABS, Row } from './maintenance.routes';

/** Equipment stops (MAI-123): planned stops approved by production, and the register of planned and unplanned stops. */
@Component({
  selector: 'erp-mnt-stops',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, SimpleTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="maintenance" prefix="mnt" [tabs]="tabs" />
    <erp-page-header [title]="'mnt.stops' | translate" icon="power_settings_new" [subtitle]="'mnt.stopsHint' | translate" />
    <section class="erp-card row">
      <select [(ngModel)]="equipment" data-testid="stop-equipment">
        @for (e of equipments(); track e['id']) { <option [value]="e['id']">{{ e['code'] }} — {{ e['name'] }}</option> }
      </select>
      <select [(ngModel)]="cause" data-testid="stop-cause">
        @for (c of causes; track c) { <option [value]="c">{{ 'mnt.stopCause.' + c | translate }}</option> }
      </select>
      <input class="grow" [(ngModel)]="description" [placeholder]="'mnt.stopDescription' | translate" data-testid="stop-description" />
      <label>{{ 'mnt.from' | translate }} <input type="datetime-local" [(ngModel)]="start" data-testid="stop-start" /></label>
      <label>{{ 'mnt.to' | translate }} <input type="datetime-local" [(ngModel)]="end" data-testid="stop-end" /></label>
      <button mat-flat-button (click)="create()" data-testid="stop-create"><mat-icon>event_busy</mat-icon>{{ 'mnt.newStop' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="stop-table" (rowClick)="selected.set($event)" />
    }
    @if (selected(); as s) {
      <section class="erp-card row" data-testid="stop-actions">
        <strong>{{ s['number'] }}</strong> {{ s['equipment_code'] }} · {{ 'mnt.stopStatus.' + s['status'] | translate }}
        @if (s['status'] === 'REQUESTED') {
          <button mat-flat-button (click)="act('approve', {})" data-testid="stop-approve"><mat-icon>verified</mat-icon>{{ 'mnt.approve' | translate }}</button>
        }
        @if (s['status'] === 'APPROVED') {
          <button mat-flat-button (click)="act('start', {})" data-testid="stop-start-now"><mat-icon>play_arrow</mat-icon>{{ 'mnt.startStop' | translate }}</button>
        }
        @if (s['status'] === 'IN_PROGRESS') {
          <button mat-flat-button (click)="act('end', { text: reason })" data-testid="stop-end-now"><mat-icon>stop</mat-icon>{{ 'mnt.endStop' | translate }}</button>
        }
        @if (s['status'] === 'REQUESTED' || s['status'] === 'APPROVED') {
          <input class="grow" [(ngModel)]="reason" [placeholder]="'mnt.reason' | translate" data-testid="stop-reason" />
          <button mat-stroked-button (click)="act('cancel', { text: reason })" data-testid="stop-cancel">{{ 'common.cancel' | translate }}</button>
        }
      </section>
    }
    <h2>{{ 'mnt.stopRegister' | translate }}</h2>
    @if (register(); as r) {
      <div class="facts">
        <div class="erp-card"><span>{{ 'mnt.plannedHours' | translate }}</span><strong data-testid="stop-planned-hours">{{ r['plannedHours'] }}</strong></div>
        <div class="erp-card"><span>{{ 'mnt.unplannedHours' | translate }}</span><strong data-testid="stop-unplanned-hours">{{ r['unplannedHours'] }}</strong></div>
      </div>
      <erp-simple-table [columns]="registerColumns" [rows]="registerRows()" testId="stop-register" />
    }
  `,
  styles: QUA_STYLES,
})
export class Stops {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = MNT_TABS;
  protected readonly causes = ['PREVENTIVE', 'REGULATORY_INSPECTION', 'CLEANING', 'PROJECT', 'SEASONAL', 'UTILITIES'];
  protected readonly equipments = signal<Row[]>([]);
  protected readonly selected = signal<Row | null>(null);
  protected readonly register = signal<Row | null>(null);
  protected readonly registerRows = computed(() => (this.register()?.['stops'] as Row[]) ?? []);
  protected readonly reload = signal(0);
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.reload()}`);
  protected equipment = '';
  protected cause = 'PREVENTIVE';
  protected description = '';
  protected start = '';
  protected end = '';
  protected reason = '';
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (r) => r['number'] as string },
    { key: 'equipment', label: 'mnt.equipment', value: (r) => `${r['equipment_code']} — ${r['equipment_name']}` },
    { key: 'cause', label: 'mnt.stopCauseLabel', value: (r) => this.translate.instant('mnt.stopCause.' + r['cause']) },
    { key: 'start', label: 'mnt.from', value: (r) => String(r['planned_start']).substring(0, 16).replace('T', ' ') },
    { key: 'end', label: 'mnt.to', value: (r) => String(r['planned_end']).substring(0, 16).replace('T', ' ') },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('mnt.stopStatus.' + r['status']),
      status: (r) => String(r['status']) },
  ];
  protected readonly registerColumns: SimpleColumn<Row>[] = [
    { key: 'kind', label: 'mnt.stopKind', value: (r) => this.translate.instant('mnt.stopKindOf.' + r['kind']) },
    { key: 'number', label: 'fin.number', value: (r) => r['number'] },
    { key: 'equipment', label: 'mnt.equipment', value: (r) => r['equipment_code'] },
    { key: 'cause', label: 'mnt.stopCauseLabel', value: (r) => this.translate.instant('mnt.stopCause.' + r['cause']) },
    { key: 'start', label: 'mnt.from', value: (r) => String(r['start_at'] ?? '').substring(0, 16).replace('T', ' ') },
    { key: 'hours', label: 'mnt.hours', value: (r) => r['hours'], numeric: true },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`maintenance/companies/${this.company.current()?.id}/stops`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      this.reload();
      if (c) {
        untracked(() => {
          this.api.get<Row[]>(`maintenance/companies/${c.id}/equipment`).subscribe({
            next: (e) => {
              this.equipments.set(e.filter((x) => x['kind'] === 'EQUIPMENT' || x['kind'] === 'COMPONENT'));
              this.equipment ||= (this.equipments()[0]?.['id'] as string) ?? '';
            },
            error: () => undefined,
          });
          this.api.get<Row>(`maintenance/companies/${c.id}/stop-register`).subscribe({ next: (r) => this.register.set(r),
            error: () => undefined });
        });
      }
    });
  }

  create(): void {
    const iso = (v: string) => (v ? new Date(v).toISOString() : null);
    this.api.post<Row>(`maintenance/companies/${this.company.current()?.id}/stops`, { equipmentId: this.equipment,
      cause: this.cause, description: this.description, plannedStart: iso(this.start), plannedEnd: iso(this.end),
      workorderId: null }).subscribe({
      next: (s) => {
        this.notify.ok('mnt.stopCreated');
        this.selected.set(s);
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }

  act(action: string, body: Row): void {
    this.api.post<Row>(`maintenance/stops/${this.selected()?.['id']}/${action}`, body).subscribe({
      next: (s) => {
        this.selected.set(s);
        this.reason = '';
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }
}
