import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row } from './quality.routes';

/** Quality documents: versions, approval by another user, review date. */
@Component({
  selector: 'erp-quality-documents',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    <erp-page-header [title]="'qua.documents' | translate" icon="description" [subtitle]="'qua.documentsHint' | translate" />
    <section class="erp-card row">
      <input [(ngModel)]="code" [placeholder]="'field.code' | translate" data-testid="doc-code" />
      <input class="grow" [(ngModel)]="title" [placeholder]="'qua.title' | translate" data-testid="doc-title" />
      <select [(ngModel)]="kind" data-testid="doc-kind">
        @for (k of kinds; track k) { <option [value]="k">{{ 'qua.docKind.' + k | translate }}</option> }
      </select>
      <input type="file" (change)="upload($event)" data-testid="doc-file" />
    </section>
    <table class="lines" data-testid="documents">
      <tr><th>{{ 'field.code' | translate }}</th><th>{{ 'qua.title' | translate }}</th><th>{{ 'qua.kind' | translate }}</th>
        <th>{{ 'qua.reviewDue' | translate }}</th><th>{{ 'field.status' | translate }}</th><th></th></tr>
      @for (d of docs(); track d['id']) {
        <tr data-testid="doc-row" [class.ko]="d['review_overdue']"><td>{{ d['code'] }} v{{ d['version'] }}</td><td>{{ d['title'] }}</td>
          <td>{{ 'qua.docKind.' + d['kind'] | translate }}</td><td>{{ d['review_due'] ?? '' }}</td>
          <td><erp-status [status]="d['status']" [label]="'qua.status.' + d['status'] | translate" /></td>
          <td>@if (d['status'] === 'DRAFT') { <button mat-stroked-button (click)="approve(d)" data-testid="doc-approve">{{ 'qua.approve' | translate }}</button> }</td></tr>
      }
    </table>
  `,
  styles: QUA_STYLES,
})
export class QualityDocuments {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = QUA_TABS;
  protected readonly kinds = ['PROCEDURE', 'SPEC', 'INSTRUCTION', 'FORM', 'HACCP_PLAN'];
  protected readonly docs = signal<Row[]>([]);
  protected code = '';
  protected title = '';
  protected kind = 'PROCEDURE';

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    this.api.get<Row[]>(`quality/companies/${this.company.current()?.id}/documents`).subscribe({
      next: (d) => this.docs.set(d), error: (e) => this.notify.error(e) });
  }

  upload(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) {
      return;
    }
    const form = new FormData();
    form.append('code', this.code);
    form.append('title', this.title);
    form.append('kind', this.kind);
    form.append('file', file);
    this.api.postForm(`quality/companies/${this.company.current()?.id}/documents`, form).subscribe({
      next: () => this.load(), error: (e) => this.notify.error(e) });
  }

  approve(d: Row): void {
    this.api.post(`quality/documents/${d['id']}/approve`).subscribe({ next: () => this.load(), error: (e) => this.notify.error(e) });
  }
}
