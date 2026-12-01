import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { COLD_TABS, Row } from './coldchain.routes';

/** Temperature sensors: live state (OK / alarm / silent), manual reading, daily register; new sensor. */
@Component({
  selector: 'erp-sensors',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, SimpleTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="coldchain" prefix="cold" [tabs]="tabs" />
    <erp-page-header [title]="'cold.sensors' | translate" icon="ac_unit" [subtitle]="'cold.sensorsHint' | translate" />
    <div class="cards">
      @for (s of sensors(); track s['id']; let n = $index) {
        <div class="erp-card sensor" data-testid="sensor-card" [class.alarm]="s['state'] === 'ALARM'">
          <div class="head"><strong>{{ s['code'] }}</strong>
            <erp-status [attr.data-testid]="'sensor-state-' + n" [status]="s['state']" [label]="'cold.state.' + s['state'] | translate" /></div>
          <div class="name">{{ s['name'] }}</div>
          <div class="value" [attr.data-testid]="'sensor-value-' + n">{{ s['last_value'] ?? '—' }} °C</div>
          <div class="range">[{{ s['min_temp'] ?? '' }} ; {{ s['max_temp'] ?? '' }}] · {{ list(s, 'locations').length }} {{ 'cold.locations' | translate }}</div>
          <div class="read">
            <input type="number" [(ngModel)]="value[n]" [attr.data-testid]="'sensor-input-' + n" />
            <button mat-stroked-button (click)="read(s, n)" [attr.data-testid]="'sensor-read-' + n"><mat-icon>thermostat</mat-icon></button>
            <button mat-button (click)="daily(s)">{{ 'cold.register' | translate }}</button>
          </div>
        </div>
      }
    </div>
    @if (register().length) {
      <h2>{{ selected() }} — {{ 'cold.register' | translate }}</h2>
      <erp-simple-table [columns]="dailyColumns" [rows]="register()" testId="sensor-daily" />
    }
    <h2>{{ 'cold.newSensor' | translate }}</h2>
    <section class="erp-card row">
      <input [(ngModel)]="code" [placeholder]="'field.code' | translate" />
      <input class="grow" [(ngModel)]="name" [placeholder]="'field.name' | translate" />
      <select [(ngModel)]="kind">@for (k of kinds; track k) { <option [value]="k">{{ 'cold.kind.' + k | translate }}</option> }</select>
      <input type="number" [(ngModel)]="min" placeholder="min °C" />
      <input type="number" [(ngModel)]="max" placeholder="max °C" />
      <input class="grow" [(ngModel)]="locations" [placeholder]="'cold.locationsHint' | translate" />
      <button mat-flat-button (click)="add()"><mat-icon>add</mat-icon>{{ 'common.new' | translate }}</button>
    </section>
  `,
  styles: QUA_STYLES + `
    .cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 16px; margin-bottom: 16px; }
    .sensor { padding: 14px 16px; display: flex; flex-direction: column; gap: 6px; }
    .sensor.alarm { outline: 2px solid var(--mat-sys-error); }
    .head { display: flex; justify-content: space-between; align-items: center; }
    .value { font-size: 28px; font-weight: 600; } .name, .range { font-size: 12px; opacity: .75; }
    .read { display: flex; gap: 6px; align-items: center; } .read input { width: 80px; padding: 6px; border-radius: 6px;
      border: 1px solid var(--mat-sys-outline-variant); background: transparent; color: inherit; }`,
})
export class Sensors {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = COLD_TABS;
  protected readonly kinds = ['ROOM', 'DOCK', 'VEHICLE', 'DISPLAY'];
  protected readonly sensors = signal<Row[]>([]);
  protected readonly register = signal<Row[]>([]);
  protected readonly selected = signal('');
  protected value: (number | null)[] = [];
  protected code = '';
  protected name = '';
  protected kind = 'ROOM';
  protected min: number | null = 0;
  protected max: number | null = 4;
  protected locations = '';
  protected readonly dailyColumns: SimpleColumn<Row>[] = [
    { key: 'day', label: 'field.date', value: (r) => r['day'] },
    { key: 'min', label: 'cold.min', value: (r) => r['min'], numeric: true },
    { key: 'max', label: 'cold.max', value: (r) => r['max'], numeric: true },
    { key: 'avg', label: 'cold.avg', value: (r) => r['avg'], numeric: true },
    { key: 'n', label: 'cold.readings', value: (r) => r['readings'], numeric: true },
    { key: 'out', label: 'cold.outOfRange', value: (r) => r['out_of_range'], numeric: true },
  ];

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    this.api.get<Row[]>(`coldchain/companies/${this.company.current()?.id}/sensors`).subscribe({
      next: (s) => this.sensors.set(s), error: (e) => this.notify.error(e) });
  }

  protected list(r: Row, key: string): unknown[] {
    return (r[key] as unknown[]) ?? [];
  }

  read(s: Row, n: number): void {
    this.api.post(`coldchain/sensors/${s['id']}/readings`, { value: this.value[n], readAt: null }).subscribe({
      next: () => {
        this.value[n] = null;
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }

  daily(s: Row): void {
    this.selected.set(String(s['code']));
    this.api.get<Row[]>(`coldchain/sensors/${s['id']}/daily`).subscribe({ next: (r) => this.register.set(r),
      error: (e) => this.notify.error(e) });
  }

  add(): void {
    this.api.post(`coldchain/companies/${this.company.current()?.id}/sensors`, { code: this.code, name: this.name,
      kind: this.kind, minTemp: this.min, maxTemp: this.max, intervalMinutes: 15,
      locationCodes: this.locations.split(',').map((x) => x.trim()).filter((x) => x) }).subscribe({
      next: () => this.load(), error: (e) => this.notify.error(e) });
  }
}
