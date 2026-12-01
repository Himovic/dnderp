import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES, QUA_TABS, Row } from './quality.routes';

/** Audit: findings (each minor / major one gets a CAPA), evidence, report, closing (SCE-029). */
@Component({
  selector: 'erp-audit-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, RouterLink, TranslatePipe],
  template: `
    <erp-tab-nav base="quality" prefix="qua" [tabs]="tabs" />
    @if (a(); as a) {
      <erp-page-header [title]="a['number'] + ' — ' + a['scope']" icon="policy"
        [subtitle]="('qua.auditKind.' + a['kind'] | translate) + ' · ' + a['planned_date'] + ' · ' + a['lead_auditor']">
        <erp-status data-testid="audit-status" [status]="a['status']" [label]="'qua.status.' + a['status'] | translate" />
      </erp-page-header>
      <table class="lines" data-testid="audit-findings">
        <tr><th>#</th><th>{{ 'qua.severityLabel' | translate }}</th><th>{{ 'qua.requirement' | translate }}</th><th>{{ 'qua.description' | translate }}</th><th>CAPA</th></tr>
        @for (f of list('findings'); track f['id']) {
          <tr data-testid="audit-finding"><td>{{ f['seq'] }}</td><td>{{ 'qua.findingSeverity.' + f['severity'] | translate }}</td>
            <td>{{ f['requirement'] ?? '' }}</td><td>{{ f['description'] }}</td>
            <td>@if (f['capa_id']) { <a [routerLink]="['/quality/capas', f['capa_id']]" data-testid="audit-capa-link">{{ f['capa_number'] }} ({{ 'qua.status.' + f['capa_status'] | translate }})</a> }</td></tr>
        }
      </table>
      @if (a['status'] === 'PLANNED' || a['status'] === 'IN_PROGRESS') {
        <section class="erp-card row">
          <select [(ngModel)]="severity" data-testid="finding-severity">
            @for (s of severities; track s) { <option [value]="s">{{ 'qua.findingSeverity.' + s | translate }}</option> }
          </select>
          <input [(ngModel)]="requirement" [placeholder]="'qua.requirement' | translate" data-testid="finding-requirement" />
          <input class="grow" [(ngModel)]="description" [placeholder]="'qua.description' | translate" data-testid="finding-description" />
          <input [(ngModel)]="owner" [placeholder]="'qua.owner' | translate" data-testid="finding-owner" />
          <button mat-stroked-button (click)="finding()" data-testid="finding-add"><mat-icon>add</mat-icon>{{ 'qua.addFinding' | translate }}</button>
        </section>
        <section class="erp-card row">
          <textarea class="grow" [(ngModel)]="report" [placeholder]="'qua.report' | translate" data-testid="audit-report"></textarea>
          <button mat-flat-button (click)="post('report', { reason: report })" data-testid="audit-report-save">{{ 'qua.saveReport' | translate }}</button>
        </section>
      }
      <h2>{{ 'qua.evidence' | translate }}</h2>
      <ul data-testid="audit-evidence">@for (d of list('evidence'); track d['id']) { <li>{{ d['title'] }}</li> }</ul>
      @if (a['status'] !== 'CLOSED') {
        <section class="erp-card row">
          <input [(ngModel)]="evidenceTitle" [placeholder]="'qua.title' | translate" data-testid="evidence-title" />
          <input type="file" (change)="upload($event)" data-testid="evidence-file" />
          @if (a['status'] === 'REPORTED') {
            <button mat-flat-button (click)="post('close', {})" data-testid="audit-close"><mat-icon>done_all</mat-icon>{{ 'qua.close' | translate }}</button>
          }
        </section>
      }
    }
  `,
  styles: QUA_STYLES,
})
export class AuditDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly tabs = QUA_TABS;
  protected readonly severities = ['OBSERVATION', 'MINOR', 'MAJOR'];
  protected readonly a = signal<Row | null>(null);
  protected severity = 'MAJOR';
  protected requirement = '';
  protected description = '';
  protected owner = '';
  protected report = '';
  protected evidenceTitle = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`quality/audits/${id}`).subscribe({ next: (a) => this.a.set(a),
        error: (e) => this.notify.error(e) }));
    });
  }

  protected list(key: string): Row[] {
    return (this.a()?.[key] as Row[]) ?? [];
  }

  finding(): void {
    this.post('findings', { severity: this.severity, requirement: this.requirement || null,
      description: this.description, capaOwner: this.owner || null });
    this.description = '';
  }

  upload(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) {
      return;
    }
    const form = new FormData();
    form.append('title', this.evidenceTitle || file.name);
    form.append('file', file);
    this.api.postForm<Row>(`quality/audits/${this.id()}/evidence`, form).subscribe({ next: (a) => this.a.set(a),
      error: (e) => this.notify.error(e) });
  }

  post(action: string, body: Row): void {
    this.api.post<Row>(`quality/audits/${this.id()}/${action}`, body).subscribe({ next: (a) => this.a.set(a),
      error: (e) => this.notify.error(e) });
  }
}
