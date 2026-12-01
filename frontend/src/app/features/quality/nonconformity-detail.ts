import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row } from './quality.routes';

/** Non-conformity: disposition by another user (PCI 3), scrap approvals (PCI 4), CAPA, closing. */
@Component({
  selector: 'erp-nonconformity-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, RouterLink, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    @if (nc(); as nc) {
      <erp-page-header [title]="nc['number'] + ' — ' + nc['title']" icon="report"
        [subtitle]="('qua.severity.' + nc['severity'] | translate) + ' · ' + nc['source'] + (nc['lot_number'] ? ' · ' + nc['lot_number'] : '')">
        <erp-status data-testid="nc-status" [status]="nc['status']" [label]="'qua.status.' + nc['status'] | translate" />
      </erp-page-header>
      <div class="facts">
        <div class="erp-card"><span>{{ 'qua.declaredBy' | translate }}</span><strong>{{ nc['declared_by'] }}</strong></div>
        <div class="erp-card"><span>{{ 'qua.lotStatus' | translate }}</span><strong data-testid="nc-lot-status">{{ nc['lot_status'] ?? '—' }}</strong></div>
        <div class="erp-card"><span>{{ 'qua.disposition' | translate }}</span>
          <strong data-testid="nc-disposition">{{ nc['disposition'] ? ('qua.disp.' + nc['disposition'] | translate) : '—' }}</strong></div>
        <div class="erp-card"><span>{{ 'qua.value' | translate }}</span><strong>{{ money(nc['value_estimate']) }}</strong></div>
      </div>
      @if (nc['description']) { <p>{{ nc['description'] }}</p> }
      @if (nc['status'] === 'OPEN') {
        <section class="erp-card row">
          <select [(ngModel)]="disposition" data-testid="nc-disp-select">
            @for (d of dispositions; track d) { <option [value]="d">{{ 'qua.disp.' + d | translate }}</option> }
          </select>
          <input class="grow" [(ngModel)]="reason" [placeholder]="'qua.reason' | translate" data-testid="nc-reason" />
          <button mat-flat-button (click)="post('disposition', { disposition, reason })" data-testid="nc-decide">{{ 'qua.decide' | translate }}</button>
        </section>
      }
      @if (nc['status'] === 'FINANCE_PENDING') {
        <section class="erp-card row">
          <input [(ngModel)]="costCenter" [placeholder]="'fin.costCenter' | translate" data-testid="nc-cc" />
          <input class="grow" [(ngModel)]="reason" [placeholder]="'qua.comment' | translate" data-testid="nc-fin-reason" />
          <button mat-flat-button (click)="post('finance-validation', { costCenter, reason })" data-testid="nc-finance">{{ 'qua.validateFinance' | translate }}</button>
        </section>
      }
      @if (nc['status'] === 'EXECUTIVE_PENDING') {
        <section class="erp-card row">
          <input class="grow" [(ngModel)]="reason" [placeholder]="'qua.comment' | translate" />
          <button mat-flat-button (click)="post('executive-validation', { reason })" data-testid="nc-executive">{{ 'qua.validateExecutive' | translate }}</button>
        </section>
      }
      <h2>{{ 'qua.capas' | translate }}</h2>
      <ul data-testid="nc-capas">
        @for (c of capas(); track c['id']) { <li><a [routerLink]="['/quality/capas', c['id']]">{{ c['number'] }} — {{ c['title'] }} ({{ 'qua.status.' + c['status'] | translate }})</a></li> }
      </ul>
      @if (nc['status'] !== 'CLOSED') {
        <section class="erp-card row">
          <input class="grow" [(ngModel)]="capaTitle" [placeholder]="'qua.title' | translate" data-testid="nc-capa-title" />
          <input [(ngModel)]="capaOwner" [placeholder]="'qua.owner' | translate" data-testid="nc-capa-owner" />
          <button mat-stroked-button (click)="createCapa()" data-testid="nc-capa-create"><mat-icon>add</mat-icon>{{ 'qua.newCapa' | translate }}</button>
          @if (nc['status'] === 'DECIDED') {
            <button mat-flat-button (click)="post('close', {})" data-testid="nc-close"><mat-icon>done_all</mat-icon>{{ 'qua.close' | translate }}</button>
          }
        </section>
      }
    }
  `,
  styles: QUA_STYLES,
})
export class NonConformityDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly router = inject(Router);
  protected readonly tabs = QUA_TABS;
  protected readonly money = amount;
  protected readonly dispositions = ['SCRAP', 'REWORK', 'DOWNGRADE', 'RETURN', 'USE_AS_IS'];
  protected readonly nc = signal<Row | null>(null);
  protected disposition = 'REWORK';
  protected reason = '';
  protected costCenter = '';
  protected capaTitle = '';
  protected capaOwner = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`quality/nonconformities/${id}`).subscribe({ next: (n) => this.nc.set(n),
        error: (e) => this.notify.error(e) }));
    });
  }

  protected capas(): Row[] {
    return (this.nc()?.['capas'] as Row[]) ?? [];
  }

  post(action: string, body: Row): void {
    this.api.post<Row>(`quality/nonconformities/${this.id()}/${action}`, body).subscribe({
      next: (n) => {
        this.nc.set(n);
        this.reason = '';
      },
      error: (e) => this.notify.error(e),
    });
  }

  createCapa(): void {
    this.api.post<Row>(`quality/companies/${this.nc()?.['company_id']}/capas`, { kind: 'CORRECTIVE',
      nonconformityId: this.id(), title: this.capaTitle, owner: this.capaOwner }).subscribe({
      next: (c) => this.router.navigate(['/quality/capas', c['id']]), error: (e) => this.notify.error(e) });
  }
}
