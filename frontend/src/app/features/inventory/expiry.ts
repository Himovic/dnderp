import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { INV_TABS, Row, qty } from './inventory.routes';

/** Lots close to their use-by date (SCE-016); the default horizon is the parameter inventory.expiry-alert-days. */
@Component({
  selector: 'erp-expiry',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="inventory" prefix="inv" [tabs]="tabs" />
    <erp-page-header [title]="'inv.expiry' | translate" icon="event_busy" [subtitle]="'inv.expiryHint' | translate">
      <mat-form-field appearance="outline" class="days"><mat-label>{{ 'inv.days' | translate }}</mat-label>
        <input matInput type="number" [(ngModel)]="days" (keyup.enter)="load()" data-testid="expiry-days" /></mat-form-field>
      <button mat-flat-button (click)="load()" data-testid="expiry-run">{{ 'common.search' | translate }}</button>
    </erp-page-header>
    <div class="grid" data-testid="expiry-list">
      @for (l of lots(); track l['id']) {
        <button class="erp-card lot" [class.critical]="daysLeft(l) <= 2" (click)="open(l)" data-testid="expiry-lot">
          <span class="d">{{ daysLeft(l) }} {{ 'inv.daysLeft' | translate }}</span>
          <strong>{{ l['lot_number'] }}</strong>
          <span>{{ l['item_code'] }} — {{ l['item_name'] }}</span>
          <span class="muted">{{ l['expiry_date'] }} · {{ fmt(l['qty_primary']) }} {{ l['stock_uom'] }} · {{ fmt(l['qty_secondary']) }} kg ·
            {{ 'inv.lotStatus.' + l['status'] | translate }}</span>
        </button>
      } @empty {
        <p class="muted">{{ 'common.noData' | translate }}</p>
      }
    </div>
  `,
  styles: `.days { width: 140px; } .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 12px; }
    .lot { display: flex; flex-direction: column; gap: 4px; text-align: start; padding: 14px 16px; cursor: pointer; font: inherit;
      color: inherit; border-inline-start: 4px solid var(--erp-warning); }
    .lot.critical { border-inline-start-color: var(--erp-danger); }
    .d { font-weight: 600; color: var(--erp-warning); } .critical .d { color: var(--erp-danger); }
    .muted { color: var(--mat-sys-on-surface-variant); font-size: 13px; }`,
})
export class Expiry {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly translate = inject(TranslateService);
  protected readonly tabs = INV_TABS;
  protected readonly fmt = qty;
  protected readonly lots = signal<Row[]>([]);
  protected days: number | null = null;

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.load());
      }
    });
  }

  load(): void {
    this.api.get<Row[]>(`inventory/companies/${this.company.current()?.id}/expiring`, { days: this.days ?? undefined })
      .subscribe({ next: (l) => this.lots.set(l), error: (e) => this.notify.error(e) });
  }

  daysLeft(l: Row): number {
    return Number(l['days_left']);
  }

  open(l: Row): void {
    this.router.navigate(['/inventory/lots', l['id']]);
  }
}
