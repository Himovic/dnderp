import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { INT_STYLES, INT_TABS, Row, at } from './integration.routes';

/**
 * A message of the replay console: its content, every attempt and action, its incidents. A FAILED or DEAD message is
 * replayed, corrected (motivated; then replayed by another user) or discarded (motivated).
 */
@Component({
  selector: 'erp-int-message',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, SimpleTable, StatusChip, RouterLink, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="integration" prefix="int" [tabs]="tabs" />
    @if (msg(); as m) {
      <erp-page-header [title]="m['interface_code'] + ' — ' + ('int.dir.' + m['direction'] | translate)" icon="mail">
        <a mat-stroked-button routerLink="/integration/messages"><mat-icon>arrow_back</mat-icon>{{ 'int.messages' | translate }}</a>
      </erp-page-header>
      <div class="row erp-card" data-testid="int-msg-head">
        <erp-status [status]="m['status']" [label]="'int.msgStatus.' + m['status'] | translate" data-testid="int-msg-status-chip" />
        <span>{{ 'int.attempts' | translate }} : <strong data-testid="int-msg-attempts">{{ m['attempts'] }}</strong></span>
        @if (m['idempotency_key']) { <span>{{ 'int.idempotencyKey' | translate }} : {{ m['idempotency_key'] }}</span> }
        @if (m['event_type']) { <span>{{ m['event_type'] }}</span> }
        <span class="muted">{{ 'int.receivedAt' | translate }} {{ time(m['created_at']) }} · {{ m['created_by'] }}</span>
        @if (m['reference']) { <span data-testid="int-msg-reference">{{ 'int.reference' | translate }} : {{ m['reference'] }}</span> }
        @if (m['next_attempt_at'] && m['status'] === 'FAILED') { <span class="muted">{{ 'int.nextAttempt' | translate }} {{ time(m['next_attempt_at']) }}</span> }
      </div>
      @if (m['last_error']) { <p class="err erp-card row" data-testid="int-msg-error">{{ m['last_error'] }}</p> }
      <h3>{{ 'int.payload' | translate }} <span class="muted">sha256 {{ m['payload_sha256'] }}</span></h3>
      @if (retryable()) {
        <textarea class="payload" [value]="payload()" (input)="payload.set($any($event.target).value)" data-testid="int-payload"></textarea>
        <div class="row erp-card">
          <input class="grow" [placeholder]="'int.reasonMin' | translate" [value]="reason()" (input)="reason.set($any($event.target).value)" data-testid="int-reason" />
          <button mat-flat-button (click)="replay()" data-testid="int-replay"><mat-icon>replay</mat-icon>{{ 'int.replay' | translate }}</button>
          <button mat-stroked-button (click)="fix()" [disabled]="payload() === m['payload']" data-testid="int-fix"><mat-icon>edit</mat-icon>{{ 'int.fix' | translate }}</button>
          <button mat-stroked-button (click)="discard()" data-testid="int-discard"><mat-icon>delete_sweep</mat-icon>{{ 'int.discard' | translate }}</button>
        </div>
        @if (m['fixed_by']) { <p class="muted">{{ 'int.fixedBy' | translate }} {{ m['fixed_by'] }} — {{ 'int.replayByOther' | translate }}</p> }
      } @else {
        <pre class="payload" data-testid="int-payload-view">{{ m['payload'] }}</pre>
      }
      <h3>{{ 'int.history' | translate }}</h3>
      <erp-simple-table [columns]="eventColumns" [rows]="events()" testId="int-msg-events" />
      <h3>{{ 'int.incidents' | translate }}</h3>
      <erp-simple-table [columns]="incidentColumns" [rows]="incidents()" testId="int-msg-incidents" />
    }
  `,
  styles: INT_STYLES,
})
export class MessageDetail {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id');
  protected readonly tabs = INT_TABS;
  protected readonly msg = signal<Row | null>(null);
  protected readonly payload = signal('');
  protected readonly reason = signal('');
  protected readonly time = at;
  protected readonly retryable = computed(() => ['FAILED', 'DEAD'].includes(String(this.msg()?.['status'])));
  protected readonly events = computed(() => (this.msg()?.['events'] as Row[]) ?? []);
  protected readonly incidents = computed(() => (this.msg()?.['incidents'] as Row[]) ?? []);
  protected readonly eventColumns: SimpleColumn<Row>[] = [
    { key: 'at', label: 'int.at', value: (r) => at(r['at'], true) },
    { key: 'actor', label: 'int.actor', value: (r) => r['actor'] },
    { key: 'action', label: 'int.action', value: (r) => this.translate.instant('int.msgAction.' + r['action']) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('int.msgStatus.' + r['status_after']) },
    { key: 'detail', label: 'int.detail', value: (r) => String(r['detail'] ?? '').split('\n---\n')[0].substring(0, 200) },
  ];
  protected readonly incidentColumns: SimpleColumn<Row>[] = [
    { key: 'kind', label: 'int.incidentKind', value: (r) => this.translate.instant('int.incidentType.' + r['kind']) },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('int.incidentStatus.' + r['status']) },
    { key: 'raised', label: 'int.raisedAt', value: (r) => at(r['raised_at']) },
    { key: 'resolved', label: 'int.resolvedBy', value: (r) => (r['resolved_by'] ? `${r['resolved_by']} ${at(r['resolved_at'])}` : '') },
    { key: 'detail', label: 'int.detail', value: (r) => String(r['detail'] ?? '').substring(0, 160) },
  ];

  constructor() {
    this.load();
  }

  load(): void {
    this.api.get<Row>(`integration/messages/${this.id}`).subscribe({
      next: (m) => {
        this.msg.set(m);
        this.payload.set(String(m['payload'] ?? ''));
      },
      error: (e) => this.notify.error(e),
    });
  }

  private done(key: string): { next: () => void; error: (e: unknown) => void } {
    return {
      next: () => {
        this.notify.ok(key);
        this.reason.set('');
        this.load();
      },
      error: (e) => {
        this.notify.error(e);
        this.load();
      },
    };
  }

  replay(): void {
    this.api.post<Row>(`integration/messages/${this.id}/replay`).subscribe(this.done('int.replayed'));
  }

  fix(): void {
    this.api.put<Row>(`integration/messages/${this.id}/payload`, { payload: this.payload(), reason: this.reason() })
      .subscribe(this.done('int.fixed'));
  }

  discard(): void {
    this.api.post<Row>(`integration/messages/${this.id}/discard`, { reason: this.reason() }).subscribe(this.done('int.discarded'));
  }
}
