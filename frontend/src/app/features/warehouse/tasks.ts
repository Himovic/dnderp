import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { qty } from '../inventory/inventory.routes';
import { Row, WMS_TABS } from './warehouse.routes';

/** Open putaway and picking tasks; a putaway is confirmed by scanning the location actually used. */
@Component({
  selector: 'erp-wms-tasks',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, FormsModule, MatButtonModule, MatButtonToggleModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="warehouse" prefix="wms" [tabs]="tabs" />
    <erp-page-header [title]="'wms.tasks' | translate" icon="assignment" [subtitle]="'wms.tasksHint' | translate">
      <mat-button-toggle-group [value]="kind()" (change)="kind.set($event.value)">
        <mat-button-toggle value="PUTAWAY" data-testid="tasks-putaway">{{ 'wms.kind.PUTAWAY' | translate }}</mat-button-toggle>
        <mat-button-toggle value="PICK" data-testid="tasks-pick">{{ 'wms.kind.PICK' | translate }}</mat-button-toggle>
      </mat-button-toggle-group>
    </erp-page-header>
    <div class="grid" data-testid="tasks-list">
      @for (t of tasks(); track t['id']) {
        <div class="erp-card task" data-testid="task">
          <div class="top"><strong>{{ t['number'] }}</strong><span class="muted">{{ t['lot_number'] }}</span></div>
          <div>{{ t['item_code'] }} — {{ t['item_name'] }}</div>
          <div class="route"><span>{{ t['from_location_code'] ?? '—' }}</span><mat-icon>arrow_forward</mat-icon>
            <strong data-testid="task-to">{{ t['to_location_code'] ?? '?' }}</strong></div>
          <div class="muted">{{ fmt(t['qty_primary']) }} · {{ fmt(t['qty_secondary']) }} kg</div>
          @if (t['kind'] === 'PUTAWAY') {
            <div class="confirm">
              <input [(ngModel)]="scans[$any(t['id'])]" [placeholder]="'wms.scanLocation' | translate" data-testid="task-scan" />
              <button mat-flat-button (click)="confirm(t)" data-testid="task-confirm">{{ 'wms.confirm' | translate }}</button>
            </div>
          }
        </div>
      } @empty { <p class="muted">{{ 'common.noData' | translate }}</p> }
    </div>
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 12px; }
    .task { display: flex; flex-direction: column; gap: 6px; padding: 14px 16px; }
    .top { display: flex; justify-content: space-between; } .muted { color: var(--mat-sys-on-surface-variant); font-size: 13px; }
    .route { display: flex; align-items: center; gap: 6px; } .confirm { display: flex; gap: 8px; }
    .confirm input { flex: 1; min-width: 0; padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant);
      background: transparent; color: inherit; }`,
})
export class Tasks {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = WMS_TABS;
  protected readonly fmt = qty;
  protected readonly kind = signal('PUTAWAY');
  protected readonly tasks = signal<Row[]>([]);
  protected scans: Record<string, string> = {};

  constructor() {
    effect(() => {
      const c = this.company.current();
      const kind = this.kind();
      if (c) {
        untracked(() => this.load(c.id, kind));
      }
    });
  }

  private load(companyId: string, kind: string): void {
    this.api.get<Page<Row>>(`warehouse/companies/${companyId}/tasks`, { kind, status: 'OPEN', size: 200 })
      .subscribe({ next: (p) => this.tasks.set(p.content), error: (e) => this.notify.error(e) });
  }

  confirm(t: Row): void {
    const id = t['id'] as string;
    this.api.post(`warehouse/tasks/${id}/confirm`, { locationCode: this.scans[id] || t['to_location_code'],
      clientRef: crypto.randomUUID() }).subscribe({
      next: () => {
        this.notify.ok('wms.confirmed');
        this.load(this.company.current()!.id, this.kind());
      },
      error: (e) => this.notify.error(e),
    });
  }
}
