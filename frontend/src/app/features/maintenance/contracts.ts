import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { MNT_TABS, Row } from './maintenance.routes';

/** Contractor contracts (MAI-122): validated by another user, consumed by work orders within ceiling and SLA. */
@Component({
  selector: 'erp-mnt-contracts',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="maintenance" prefix="mnt" [tabs]="tabs" />
    <erp-page-header [title]="'mnt.contracts' | translate" icon="contract" [subtitle]="'mnt.contractsHint' | translate" />
    <section class="erp-card row">
      <input [(ngModel)]="code" [placeholder]="'field.code' | translate" data-testid="ct-code" />
      <input [(ngModel)]="supplier" [placeholder]="'pur.supplier' | translate" data-testid="ct-supplier" />
      <select [(ngModel)]="kind" data-testid="ct-kind">
        @for (k of kinds; track k) { <option [value]="k">{{ 'mnt.contractKind.' + k | translate }}</option> }
      </select>
      <input class="grow" [(ngModel)]="subject" [placeholder]="'mnt.contractSubject' | translate" data-testid="ct-subject" />
      <label>{{ 'mnt.from' | translate }} <input type="date" [(ngModel)]="start" data-testid="ct-start" /></label>
      <label>{{ 'mnt.to' | translate }} <input type="date" [(ngModel)]="end" data-testid="ct-end" /></label>
      <input type="number" [(ngModel)]="ceiling" [placeholder]="'mnt.ceiling' | translate" data-testid="ct-ceiling" />
      <input type="number" [(ngModel)]="sla" [placeholder]="'mnt.slaHours' | translate" data-testid="ct-sla" />
      <select multiple [(ngModel)]="equipmentIds" data-testid="ct-equipment">
        @for (e of equipments(); track e['id']) { <option [value]="e['id']">{{ e['code'] }} — {{ e['name'] }}</option> }
      </select>
      <button mat-flat-button (click)="create()" data-testid="ct-create"><mat-icon>add</mat-icon>{{ 'mnt.newContract' | translate }}</button>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="ct-table" (rowClick)="open($event)" />
    }
    @if (selected(); as c) {
      <section class="erp-card" data-testid="ct-detail">
        <div class="facts">
          <div><span>{{ 'field.code' | translate }}</span>{{ c['code'] }}</div>
          <div><span>{{ 'pur.supplier' | translate }}</span>{{ c['supplier_name'] }}</div>
          <div><span>{{ 'field.status' | translate }}</span><span data-testid="ct-state">{{ 'mnt.contractState.' + c['state'] | translate }}</span></div>
          <div><span>{{ 'mnt.consumed' | translate }}</span><span data-testid="ct-consumed">{{ c['consumed'] }}</span></div>
          <div><span>{{ 'mnt.remaining' | translate }}</span>{{ c['remaining'] ?? '—' }}</div>
          <div><span>{{ 'mnt.slaHours' | translate }}</span>{{ c['response_hours'] ?? '—' }}</div>
        </div>
        <table class="lines">
          <tr><th>{{ 'mnt.workorders' | translate }}</th><th>{{ 'mnt.service' | translate }}</th><th>{{ 'fin.amount' | translate }}</th><th>{{ 'mnt.responseHours' | translate }}</th></tr>
          @for (s of services(); track s['id']) {
            <tr><td>{{ s['workorder_number'] }}</td><td>{{ s['description'] }}</td><td>{{ s['amount'] }}</td>
              <td [class.ko]="s['late']">{{ s['response_hours'] ?? '—' }}</td></tr>
          }
        </table>
        <div class="row">
          @if (c['status'] === 'DRAFT') {
            <button mat-flat-button (click)="act('validate', {})" data-testid="ct-validate"><mat-icon>verified</mat-icon>{{ 'qua.validate' | translate }}</button>
          }
          @if (c['status'] !== 'TERMINATED') {
            <input class="grow" [(ngModel)]="reason" [placeholder]="'mnt.reason' | translate" data-testid="ct-reason" />
            <button mat-stroked-button (click)="act('terminate', { text: reason })" data-testid="ct-terminate"><mat-icon>block</mat-icon>{{ 'mnt.terminate' | translate }}</button>
          }
        </div>
      </section>
    }
  `,
  styles: QUA_STYLES,
})
export class Contracts {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly lookup = inject(Lookup);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = MNT_TABS;
  protected readonly kinds = ['MAINTENANCE', 'REGULATORY_INSPECTION', 'ON_CALL', 'CALIBRATION', 'CLEANING'];
  protected readonly equipments = signal<Row[]>([]);
  protected readonly selected = signal<Row | null>(null);
  protected readonly services = computed(() => (this.selected()?.['services'] as Row[]) ?? []);
  protected readonly reload = signal(0);
  protected readonly key = computed(() => `${this.company.current()?.id}-${this.reload()}`);
  protected code = '';
  protected supplier = '';
  protected kind = 'MAINTENANCE';
  protected subject = '';
  protected start = new Date().toISOString().substring(0, 10);
  protected end = '';
  protected ceiling: number | null = null;
  protected sla: number | null = null;
  protected equipmentIds: string[] = [];
  protected reason = '';
  protected readonly columns: Column<Row>[] = [
    { key: 'code', label: 'field.code', value: (r) => r['code'] as string },
    { key: 'supplier', label: 'pur.supplier', value: (r) => r['supplier_name'] as string },
    { key: 'kind', label: 'mnt.contractKindLabel', value: (r) => this.translate.instant('mnt.contractKind.' + r['kind']) },
    { key: 'end', label: 'mnt.to', value: (r) => r['end_date'] as string },
    { key: 'consumed', label: 'mnt.consumed', value: (r) => `${r['consumed']}${r['ceiling_amount'] ? ' / ' + r['ceiling_amount'] : ''}` },
    { key: 'state', label: 'field.status', value: (r) => this.translate.instant('mnt.contractState.' + r['state']),
      status: (r) => String(r['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`maintenance/companies/${this.company.current()?.id}/contracts`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`maintenance/companies/${c.id}/equipment`).subscribe({
          next: (e) => this.equipments.set(e.filter((x) => x['kind'] === 'EQUIPMENT' || x['kind'] === 'COMPONENT')),
          error: () => undefined,
        }));
      }
    });
  }

  async create(): Promise<void> {
    const supplierId = await this.lookup.partner(this.supplier);
    this.api.post<Row>(`maintenance/companies/${this.company.current()?.id}/contracts`, { code: this.code, supplierId,
      kind: this.kind, subject: this.subject, startDate: this.start, endDate: this.end, ceilingAmount: this.ceiling,
      responseHours: this.sla, noticeDays: 30, equipmentIds: this.equipmentIds }).subscribe({
      next: (c) => {
        this.notify.ok('mnt.contractCreated');
        this.selected.set(c);
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }

  open(r: Row): void {
    this.api.get<Row>(`maintenance/contracts/${r['id']}`).subscribe({ next: (c) => this.selected.set(c), error: (e) => this.notify.error(e) });
  }

  act(action: string, body: Row): void {
    this.api.post<Row>(`maintenance/contracts/${this.selected()?.['id']}/${action}`, body).subscribe({
      next: (c) => {
        this.selected.set(c);
        this.reload.update((v) => v + 1);
      },
      error: (e) => this.notify.error(e),
    });
  }
}
