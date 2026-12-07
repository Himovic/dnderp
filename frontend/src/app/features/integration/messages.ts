import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { INT_STYLES, INT_TABS, Row, at } from './integration.routes';

/** Message journal and replay console: filter, open a message, replay every failed message of the filter. */
@Component({
  selector: 'erp-int-messages',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="integration" prefix="int" [tabs]="tabs" />
    <erp-page-header [title]="'int.messages' | translate" icon="forum" [subtitle]="'int.messagesHint' | translate">
      <button mat-stroked-button (click)="replayFailed()" data-testid="int-replay-all"><mat-icon>replay</mat-icon>{{ 'int.replayFailed' | translate }}</button>
    </erp-page-header>
    <div class="row erp-card">
      <input [placeholder]="'int.code' | translate" [value]="code()" (change)="code.set($any($event.target).value.trim())" data-testid="int-msg-interface" />
      <select (change)="status.set($any($event.target).value)" data-testid="int-msg-status">
        <option value="" [selected]="!status()">{{ 'int.allStatuses' | translate }}</option>
        @for (s of statuses; track s) { <option [value]="s" [selected]="s === status()">{{ 'int.msgStatus.' + s | translate }}</option> }
      </select>
      <select (change)="direction.set($any($event.target).value)" data-testid="int-msg-direction">
        <option value="">{{ 'int.allDirections' | translate }}</option>
        @for (d of ['IN', 'OUT']; track d) { <option [value]="d">{{ 'int.dir.' + d | translate }}</option> }
      </select>
      @if (replayed(); as r) { <span class="muted" data-testid="int-replay-result">{{ r }}</span> }
    </div>
    <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="int-messages" (rowClick)="open($event)" />
  `,
  styles: INT_STYLES,
})
export class IntegrationMessages {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly tabs = INT_TABS;
  protected readonly statuses = ['RECEIVED', 'PROCESSING', 'PROCESSED', 'FAILED', 'DEAD', 'DISCARDED'];
  protected readonly code = signal('');
  protected readonly status = signal('');
  protected readonly direction = signal('');
  protected readonly reload = signal(0);
  protected readonly replayed = signal('');
  protected readonly key = computed(() => `${this.code()}-${this.status()}-${this.direction()}-${this.reload()}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'at', label: 'int.receivedAt', value: (r) => at(r['created_at'], true) },
    { key: 'interface', label: 'int.code', value: (r) => r['interface_code'] as string },
    { key: 'direction', label: 'int.direction', value: (r) => this.translate.instant('int.dir.' + r['direction']) },
    { key: 'key', label: 'int.idempotencyKey', value: (r) => (r['idempotency_key'] ?? r['event_type'] ?? '') as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('int.msgStatus.' + r['status']), status: (r) => String(r['status']) },
    { key: 'attempts', label: 'int.attempts', value: (r) => String(r['attempts'] ?? 0) },
    { key: 'error', label: 'int.lastError', value: (r) => String(r['last_error'] ?? '').substring(0, 80) },
    { key: 'reference', label: 'int.reference', value: (r) => (r['reference'] ?? '') as string },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>('integration/messages', {
      interfaceCode: this.code(), status: this.status(), direction: this.direction(), page: r.page, size: r.size,
    });

  constructor() {
    const q = inject(ActivatedRoute).snapshot.queryParamMap;
    this.code.set(q.get('interface') ?? '');
    this.status.set(q.get('status') ?? '');
  }

  open(r: Row): void {
    this.router.navigate(['/integration/messages', r['id']]);
  }

  /** Replays the FAILED and DEAD messages of the current interface filter (one result per message). */
  replayFailed(): void {
    const ids: string[] = [];
    const collect = (status: string, next: () => void) =>
      this.api.get<Page<Row>>('integration/messages', { interfaceCode: this.code(), status, direction: this.direction(), size: 200 })
        .subscribe({ next: (p) => { ids.push(...p.content.map((m) => String(m['id']))); next(); }, error: (e) => this.notify.error(e) });
    collect('FAILED', () => collect('DEAD', () => {
      if (ids.length === 0) {
        this.replayed.set(this.translate.instant('int.nothingToReplay'));
        return;
      }
      this.api.post<Row[]>('integration/messages/replay', { ids }).subscribe({
        next: (res) => {
          const ok = res.filter((x) => x['status'] === 'PROCESSED' || x['status'] === 'RECEIVED').length;
          this.replayed.set(this.translate.instant('int.replayedCount', { ok, total: res.length }));
          this.reload.update((v) => v + 1);
        },
        error: (e) => this.notify.error(e),
      });
    }));
  }
}
