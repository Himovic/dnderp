import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { Row } from './logistics.routes';

/** Trip planning: shipped delivery notes waiting for delivery are grouped on a vehicle and a driver. */
@Component({
  selector: 'erp-trips',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, DataTable, FormsModule, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatSelectModule,
    TranslatePipe],
  template: `
    <erp-page-header [title]="'log.trips' | translate" icon="local_shipping" [subtitle]="'log.tripsHint' | translate" />
    <section class="erp-card plan">
      <div class="row">
        <mat-form-field appearance="outline"><mat-label>{{ 'log.vehicle' | translate }}</mat-label>
          <mat-select [(ngModel)]="vehicle" data-testid="trip-vehicle">
            @for (v of vehicles(); track v['id']) { <mat-option [value]="v['id']">{{ v['code'] }} — {{ v['plate'] }}</mat-option> }
          </mat-select></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'log.driver' | translate }}</mat-label>
          <mat-select [(ngModel)]="driver" data-testid="trip-driver">
            @for (d of drivers(); track d['id']) { <mat-option [value]="d['id']">{{ d['name'] }}</mat-option> }
          </mat-select></mat-form-field>
        <button mat-flat-button (click)="plan()" data-testid="trip-plan">{{ 'log.plan' | translate }}</button>
      </div>
      <div class="deliveries" data-testid="to-route">
        @for (d of toRoute(); track d['id']) {
          <mat-checkbox [checked]="picked.has($any(d['id']))" (change)="toggle($any(d['id']))" data-testid="to-route-item">
            {{ d['number'] }} — {{ d['customerName'] }} ({{ d['orderNumber'] }})</mat-checkbox>
        } @empty { <span class="muted">{{ 'log.nothingToRoute' | translate }}</span> }
      </div>
    </section>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="trips-table" (rowClick)="open($event)" />
    }
  `,
  styles: `.plan { padding: 12px 16px; margin-bottom: 16px; } .row { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; }
    .deliveries { display: flex; flex-direction: column; } .muted { color: var(--mat-sys-on-surface-variant); }`,
})
export class Trips {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly vehicles = signal<Row[]>([]);
  protected readonly drivers = signal<Row[]>([]);
  protected readonly toRoute = signal<Row[]>([]);
  protected readonly picked = new Set<string>();
  protected readonly key = computed(() => this.company.current()?.id);
  protected vehicle = '';
  protected driver = '';
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (t) => t['number'] as string },
    { key: 'date', label: 'fin.date', value: (t) => t['trip_date'] as string },
    { key: 'vehicle', label: 'log.vehicle', value: (t) => t['vehicle_code'] as string },
    { key: 'driver', label: 'log.driver', value: (t) => t['driver_name'] as string },
    { key: 'stops', label: 'log.stops', value: (t) => t['stops'] as number },
    { key: 'status', label: 'field.status', value: (t) => this.translate.instant('log.status.' + t['status']),
      status: (t) => String(t['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`logistics/companies/${this.company.current()?.id}/trips`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => {
          this.api.get<Row>(`logistics/companies/${c.id}/fleet`).subscribe((f) => {
            this.vehicles.set((f['vehicles'] as Row[]) ?? []);
            this.drivers.set((f['drivers'] as Row[]) ?? []);
          });
          this.api.get<Row[]>(`logistics/companies/${c.id}/to-route`).subscribe((d) => this.toRoute.set(d));
        });
      }
    });
  }

  toggle(id: string): void {
    if (this.picked.has(id)) {
      this.picked.delete(id);
    } else {
      this.picked.add(id);
    }
  }

  plan(): void {
    this.api.post<Row>(`logistics/companies/${this.company.current()?.id}/trips`, { date: null, vehicleId: this.vehicle,
      driverId: this.driver, deliveryIds: [...this.picked] }).subscribe({
      next: (t) => this.router.navigate(['/logistics/trips', t['id']]),
      error: (e) => this.notify.error(e),
    });
  }

  open(t: Row): void {
    this.router.navigate(['/logistics/trips', t['id']]);
  }
}
