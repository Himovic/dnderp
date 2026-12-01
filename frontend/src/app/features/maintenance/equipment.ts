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
import { MNT_TABS, Row } from './maintenance.routes';

/** Equipment tree (no depth limit), criticality, counters and readings, equipment sheet with history. */
@Component({
  selector: 'erp-equipment',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="maintenance" prefix="mnt" [tabs]="tabs" />
    <erp-page-header [title]="'mnt.equipment' | translate" icon="precision_manufacturing" [subtitle]="'mnt.equipmentHint' | translate" />
    <table class="lines" data-testid="eq-tree">
      <tr><th>{{ 'field.code' | translate }}</th><th>{{ 'field.name' | translate }}</th><th>{{ 'mnt.kind' | translate }}</th>
        <th>{{ 'mnt.criticality' | translate }}</th><th>{{ 'fin.costCenter' | translate }}</th><th>{{ 'field.status' | translate }}</th></tr>
      @for (e of tree(); track e['id']) {
        <tr data-testid="eq-row" class="clickable" (click)="open(e)">
          <td [style.padding-inline-start.px]="8 + 20 * $any(e['depth'])">{{ e['code'] }}</td><td>{{ e['name'] }}</td>
          <td>{{ 'mnt.eqKind.' + e['kind'] | translate }}</td><td>{{ e['criticality'] }}</td><td>{{ e['cost_center'] ?? '' }}</td>
          <td><erp-status [status]="e['status']" [label]="'mnt.eqStatus.' + e['status'] | translate" /></td></tr>
      }
    </table>
    @if (sheet(); as s) {
      <h2>{{ s['code'] }} — {{ s['name'] }}</h2>
      <div class="facts">
        <div class="erp-card"><span>{{ 'mnt.serial' | translate }}</span><strong>{{ s['serial_number'] ?? '—' }}</strong></div>
        <div class="erp-card"><span>{{ 'mnt.commissioned' | translate }}</span><strong>{{ s['commissioned_on'] ?? '—' }}</strong></div>
        @for (c of list(s, 'counters'); track c['id']; let n = $index) {
          <div class="erp-card"><span>{{ 'mnt.counter' | translate }} {{ c['code'] }}</span>
            <strong [attr.data-testid]="'counter-value-' + n">{{ c['last_value'] }} {{ c['unit'] }}</strong>
            <div class="row inline"><input type="number" [(ngModel)]="reading[n]" [attr.data-testid]="'counter-input-' + n" />
              <button mat-stroked-button (click)="read(c, n)" [attr.data-testid]="'counter-read-' + n">{{ 'mnt.read' | translate }}</button></div></div>
        }
      </div>
      <h3>{{ 'mnt.history' | translate }}</h3>
      <table class="lines" data-testid="eq-history">
        @for (h of list(s, 'history'); track h['id']) {
          <tr><td>{{ h['number'] }}</td><td>{{ 'mnt.kindOf.' + h['kind'] | translate }}</td><td>{{ h['title'] }}</td>
            <td>{{ h['diagnosis'] ?? '' }}</td><td>{{ h['total_cost'] }}</td><td>{{ 'mnt.status.' + h['status'] | translate }}</td></tr>
        }
      </table>
    }
    <h2>{{ 'mnt.newEquipment' | translate }}</h2>
    <section class="erp-card row">
      <input [(ngModel)]="code" [placeholder]="'field.code' | translate" />
      <input class="grow" [(ngModel)]="name" [placeholder]="'field.name' | translate" />
      <select [(ngModel)]="kind">@for (k of kinds; track k) { <option [value]="k">{{ 'mnt.eqKind.' + k | translate }}</option> }</select>
      <select [(ngModel)]="parent"><option value="">—</option>@for (e of tree(); track e['id']) { <option [value]="e['id']">{{ e['code'] }}</option> }</select>
      <select [(ngModel)]="criticality"><option>A</option><option>B</option><option>C</option></select>
      <input [(ngModel)]="costCenter" [placeholder]="'fin.costCenter' | translate" />
      <button mat-flat-button (click)="create()"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
  `,
  styles: QUA_STYLES + ` .clickable { cursor: pointer; } .inline { padding: 4px 0 0; margin: 0; } .inline input { width: 90px; }`,
})
export class Equipment {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = MNT_TABS;
  protected readonly kinds = ['SITE', 'LINE', 'EQUIPMENT', 'COMPONENT'];
  protected readonly tree = signal<Row[]>([]);
  protected readonly sheet = signal<Row | null>(null);
  protected reading: (number | null)[] = [];
  protected code = '';
  protected name = '';
  protected kind = 'EQUIPMENT';
  protected parent = '';
  protected criticality = 'B';
  protected costCenter = '';

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    this.api.get<Row[]>(`maintenance/companies/${this.company.current()?.id}/equipment`).subscribe({
      next: (t) => this.tree.set(t), error: (e) => this.notify.error(e) });
  }

  protected list(r: Row, key: string): Row[] {
    return (r[key] as Row[]) ?? [];
  }

  open(e: Row): void {
    this.api.get<Row>(`maintenance/equipment/${e['id']}`).subscribe({ next: (s) => this.sheet.set(s), error: (err) => this.notify.error(err) });
  }

  read(c: Row, n: number): void {
    this.api.post(`maintenance/counters/${c['id']}/readings`, { value: this.reading[n] }).subscribe({
      next: () => {
        const s = this.sheet();
        if (s) {
          this.open(s);
        }
      },
      error: (e) => this.notify.error(e),
    });
  }

  create(): void {
    this.api.post(`maintenance/companies/${this.company.current()?.id}/equipment`, { code: this.code, name: this.name,
      parentId: this.parent || null, kind: this.kind, criticality: this.criticality, costCenter: this.costCenter || null,
      locationCode: null, supplierId: null, serialNumber: null, commissionedOn: null, warrantyUntil: null,
      permitRequired: false }).subscribe({ next: () => this.load(), error: (e) => this.notify.error(e) });
  }
}
