import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { Row } from './logistics.routes';

/** Trip: departure, temperature readings, stops delivered with the signed BL (PCI 4), excursion acknowledgement, return. */
@Component({
  selector: 'erp-trip-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, StatusChip, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, TranslatePipe],
  template: `
    @if (trip(); as t) {
      <erp-page-header [title]="t['number'] + ''" icon="local_shipping" [subtitle]="obj(t, 'vehicle')['code'] + ' · ' + obj(t, 'driver')['name']">
        <erp-status data-testid="trip-status" [status]="t['status']" [label]="'log.status.' + t['status'] | translate" />
      </erp-page-header>
      <section class="erp-card row">
        @if (t['status'] === 'PLANNED') {
          <button mat-flat-button (click)="post('depart', {})" data-testid="trip-depart"><mat-icon>play_arrow</mat-icon>{{ 'log.depart' | translate }}</button>
        }
        @if (t['status'] === 'IN_PROGRESS') {
          <mat-form-field appearance="outline" class="small"><mat-label>°C</mat-label>
            <input matInput type="number" [(ngModel)]="temperature" data-testid="trip-temp" /></mat-form-field>
          <button mat-stroked-button (click)="post('temperatures', { temperature })" data-testid="trip-temp-add">{{ 'log.recordTemp' | translate }}</button>
          <mat-form-field appearance="outline" class="small"><mat-label>km</mat-label>
            <input matInput type="number" [(ngModel)]="km" data-testid="trip-km" /></mat-form-field>
          <button mat-flat-button (click)="post('close', { km })" data-testid="trip-close">{{ 'log.close' | translate }}</button>
        }
        @if (t['status'] === 'CLOSED') { <span data-testid="trip-cost">{{ 'log.cost' | translate }} {{ money(t['cost']) }} DA · {{ t['km'] }} km</span> }
      </section>
      <h2>{{ 'log.stops' | translate }}</h2>
      <table class="lines" data-testid="trip-stops">
        @for (s of list(t, 'stops'); track s['id']) {
          <tr data-testid="trip-stop"><td>{{ s['seq'] }}</td><td>{{ s['delivery_number'] }}</td><td>{{ s['customer_name'] }}</td>
            <td><erp-status [status]="s['status']" [label]="'log.stopStatus.' + s['status'] | translate" /></td>
            <td>@if (t['status'] === 'IN_PROGRESS' && s['status'] === 'PENDING') {
              <input [(ngModel)]="signer" [placeholder]="'sal.signedBy' | translate" data-testid="stop-signer" />
              <input type="file" accept=".pdf,image/*" (change)="deliver(s, $event)" data-testid="stop-file" /> }</td></tr>
        }
      </table>
      <h2>{{ 'log.temperatures' | translate }}</h2>
      <table class="lines" data-testid="trip-temps">
        @for (r of list(t, 'temperatures'); track r['id']) {
          <tr [class.ko]="r['out_of_range']"><td>{{ str(r['read_at']).substring(11, 16) }}</td><td>{{ r['temperature'] }} °C</td>
            <td>{{ r['out_of_range'] ? ('log.excursion' | translate) : '' }}</td></tr>
        }
      </table>
      @if (t['excursion_ack_by']) { <p data-testid="trip-ack">{{ 'log.acknowledged' | translate }} : {{ t['excursion_ack_by'] }}</p> }
      @else {
        <section class="erp-card row">
          <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'inv.reason' | translate }}</mat-label>
            <input matInput [(ngModel)]="reason" data-testid="trip-ack-reason" /></mat-form-field>
          <button mat-stroked-button (click)="post('acknowledge-excursion', { reason })" data-testid="trip-ack-run">{{ 'log.acknowledge' | translate }}</button>
        </section>
      }
    }
  `,
  styles: `.row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 8px 0; }
    .small { width: 120px; } .grow { flex: 1; min-width: 240px; } .lines td { padding: 6px 8px; } .ko { color: var(--erp-danger); }`,
})
export class TripDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly money = amount;
  protected readonly trip = signal<Row | null>(null);
  protected temperature: number | null = null;
  protected km: number | null = null;
  protected signer = '';
  protected reason = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`logistics/trips/${id}`).subscribe({ next: (t) => this.trip.set(t),
        error: (e) => this.notify.error(e) }));
    });
  }

  protected obj(t: Row, key: string): Row {
    return (t[key] as Row) ?? {};
  }

  protected list(t: Row, key: string): Row[] {
    return (t[key] as Row[]) ?? [];
  }

  protected str(v: unknown): string {
    return String(v ?? '');
  }

  post(action: string, body: unknown): void {
    this.api.post<Row>(`logistics/trips/${this.id()}/${action}`, body).subscribe({ next: (t) => this.trip.set(t),
      error: (e) => this.notify.error(e) });
  }

  deliver(s: Row, event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    const form = new FormData();
    form.append('signedBy', this.signer);
    if (file) {
      form.append('file', file);
    }
    this.api.postForm<Row>(`logistics/stops/${s['id']}/deliver`, form).subscribe({ next: (t) => this.trip.set(t),
      error: (e) => this.notify.error(e) });
  }
}
