import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row } from './quality.routes';

/** CAPA: structured root-cause analysis (PCI 5), plan validation, actions with evidence, effectiveness (PCI 6). */
@Component({
  selector: 'erp-capa-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    @if (c(); as c) {
      <erp-page-header [title]="c['number'] + ' — ' + c['title']" icon="build_circle"
        [subtitle]="('qua.owner' | translate) + ' ' + c['owner'] + (c['nonconformity_number'] ? ' · NC ' + c['nonconformity_number'] : '')">
        <erp-status data-testid="capa-status" [status]="c['status']" [label]="'qua.status.' + c['status'] | translate" />
      </erp-page-header>
      @if (c['status'] === 'DRAFT') {
        <section class="erp-card row">
          <select [(ngModel)]="method" data-testid="capa-method">
            <option value="">{{ 'qua.method' | translate }}</option>
            @for (m of methods; track m) { <option [value]="m">{{ 'qua.methods.' + m | translate }}</option> }
          </select>
          <textarea class="grow" [(ngModel)]="rootCause" [placeholder]="'qua.rootCause' | translate" data-testid="capa-root"></textarea>
          <textarea class="grow" [(ngModel)]="actions" [placeholder]="'qua.actionsHint' | translate" data-testid="capa-actions"></textarea>
          <button mat-stroked-button (click)="analyse()" data-testid="capa-analyse"><mat-icon>psychology</mat-icon>{{ 'qua.analyse' | translate }}</button>
          <button mat-flat-button (click)="post('validate-plan', {})" data-testid="capa-validate"><mat-icon>verified</mat-icon>{{ 'qua.validatePlan' | translate }}</button>
        </section>
      }
      @if (c['root_cause']) {
        <div class="facts">
          <div class="erp-card"><span>{{ 'qua.method' | translate }}</span><strong>{{ 'qua.methods.' + c['method'] | translate }}</strong></div>
          <div class="erp-card"><span>{{ 'qua.rootCause' | translate }}</span><strong data-testid="capa-root-view">{{ c['root_cause'] }}</strong></div>
          <div class="erp-card"><span>{{ 'qua.effectivenessDue' | translate }}</span><strong data-testid="capa-due">{{ c['effectiveness_due'] ?? '—' }}</strong></div>
        </div>
      }
      <table class="lines" data-testid="capa-action-rows">
        <tr><th>#</th><th>{{ 'qua.action' | translate }}</th><th>{{ 'qua.owner' | translate }}</th><th>{{ 'qua.due' | translate }}</th><th>{{ 'qua.evidence' | translate }}</th><th></th></tr>
        @for (a of list('actions'); track a['id']; let n = $index) {
          <tr data-testid="capa-action">
            <td>{{ a['seq'] }}</td><td>{{ a['description'] }}</td><td>{{ a['owner'] }}</td><td>{{ a['due_date'] }}</td>
            <td>@if (!a['done_at'] && c['status'] === 'PLAN_VALIDATED') {
                <input [(ngModel)]="evidence[n]" [attr.data-testid]="'capa-evidence-' + n" />
              } @else { {{ a['evidence'] ?? '' }} }</td>
            <td>@if (!a['done_at'] && c['status'] === 'PLAN_VALIDATED') {
                <button mat-stroked-button (click)="complete(a, n)" [attr.data-testid]="'capa-done-' + n"><mat-icon>check</mat-icon></button>
              } @else if (a['done_at']) { ✓ {{ a['done_by'] }} }</td>
          </tr>
        }
      </table>
      @if (c['status'] === 'IMPLEMENTED') {
        <section class="erp-card row">
          <input class="grow" [(ngModel)]="comment" [placeholder]="'qua.comment' | translate" data-testid="capa-eff-comment" />
          <button mat-flat-button (click)="post('effectiveness', { effective: true, comment })" data-testid="capa-effective">{{ 'qua.effective' | translate }}</button>
          <button mat-stroked-button (click)="post('effectiveness', { effective: false, comment })" data-testid="capa-ineffective">{{ 'qua.ineffective' | translate }}</button>
        </section>
      }
    }
  `,
  styles: QUA_STYLES,
})
export class CapaDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = QUA_TABS;
  protected readonly methods = ['FIVE_WHY', 'ISHIKAWA', 'EIGHT_D'];
  protected readonly c = signal<Row | null>(null);
  protected method = '';
  protected rootCause = '';
  protected actions = '';
  protected comment = '';
  protected evidence: string[] = [];

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`quality/capas/${id}`).subscribe({ next: (c) => this.show(c),
        error: (e) => this.notify.error(e) }));
    });
  }

  private show(c: Row): void {
    this.c.set(c);
    this.method ||= (c['method'] as string) ?? '';
    this.rootCause ||= (c['root_cause'] as string) ?? '';
  }

  protected list(key: string): Row[] {
    return (this.c()?.[key] as Row[]) ?? [];
  }

  analyse(): void {
    // one action per line: description | owner | due date (owner and date optional)
    const actions = this.actions.split('\n').map((l) => l.trim()).filter((l) => l).map((l) => {
      const [description, owner, dueDate] = l.split('|').map((x) => x.trim());
      return { description, owner: owner || null, dueDate: dueDate || null };
    });
    this.post('analysis', { method: this.method || null, rootCause: this.rootCause, actions });
  }

  complete(a: Row, n: number): void {
    this.api.post<Row>(`quality/capa-actions/${a['id']}/complete`, { reason: this.evidence[n] ?? '' }).subscribe({
      next: (c) => this.show(c), error: (e) => this.notify.error(e) });
  }

  post(action: string, body: Row): void {
    this.api.post<Row>(`quality/capas/${this.id()}/${action}`, body).subscribe({ next: (c) => this.show(c),
      error: (e) => this.notify.error(e) });
  }
}
