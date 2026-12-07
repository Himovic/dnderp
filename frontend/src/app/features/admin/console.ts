import { JsonPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { AdminNav } from './admin-nav';
import { download } from './audit';

/** Technical console: health, pending events, batch jobs with relaunch. */
@Component({
  selector: 'erp-console',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, MatButtonModule, JsonPipe, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1>{{ 'admin.console' | translate }}</h1>
    @if (status(); as s) {
      @for (job of jobs(); track job) {
        <button mat-stroked-button (click)="run(job)">▶ {{ job }}</button>
      }
      <button mat-stroked-button (click)="republish()">{{ 'admin.republish' | translate }}</button>
      <h2>{{ 'admin.exports' | translate }}</h2>
      <p>{{ 'admin.exportsHint' | translate }}</p>
      <div data-testid="admin-exports">
        @for (k of exports(); track k) {
          <button mat-stroked-button (click)="export(k)" [attr.data-testid]="'admin-export-' + k">⤓ {{ 'admin.export.' + k | translate }}</button>
        }
      </div>
      <pre data-testid="console-status">{{ s | json }}</pre>
    }
  `,
})
export class Console {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly status = signal<Record<string, unknown> | null>(null);
  protected readonly jobs = signal<string[]>([]);
  protected readonly exports = signal<string[]>([]);

  constructor() {
    this.load();
    this.api.get<string[]>('platform/console/exports').subscribe({ next: (e) => this.exports.set(e), error: () => this.exports.set([]) });
  }

  /** Controlled export (users, role assignments, permissions, SoD rules, parameters): logged with the user. */
  export(kind: string): void {
    this.api.blob(`platform/console/exports/${kind}`).subscribe({
      next: (b) => download(b, `admin-${kind}.csv`),
      error: (e) => this.notify.error(e),
    });
  }

  load(): void {
    this.api.get<Record<string, unknown>>('platform/console/status').subscribe({
      next: (s) => {
        this.status.set(s);
        this.jobs.set((s['jobs'] as string[]) ?? []);
      },
      error: (e) => this.notify.error(e),
    });
  }

  run(job: string): void {
    this.api.post(`platform/console/jobs/${job}/run`).subscribe({ next: () => this.load(), error: (e) => this.notify.error(e) });
  }

  republish(): void {
    this.api.post('platform/console/events/republish').subscribe({ next: () => this.load(), error: (e) => this.notify.error(e) });
  }
}
