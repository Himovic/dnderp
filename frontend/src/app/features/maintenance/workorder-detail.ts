import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { StatusChip } from '../../shared/status-chip';
import { TabNav } from '../../shared/tab-nav';
import { QUA_STYLES } from '../quality/quality.routes';
import { MNT_TABS, Row } from './maintenance.routes';

/**
 * Work order: diagnosis with history (PCI 1), planning and parts reservation, permit and lockout (PCI 2), store
 * issues (PCI 3), hours, report, external services (PCI 4), acceptance by production (PCI 5), valuation and closing.
 */
@Component({
  selector: 'erp-workorder-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, StatusChip, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="maintenance" prefix="mnt" [tabs]="tabs" />
    @if (w(); as w) {
      <erp-page-header [title]="w['number'] + ' — ' + w['title']" icon="engineering"
        [subtitle]="('mnt.kindOf.' + w['kind'] | translate) + ' · P' + w['priority'] + ' · ' + w['equipment_code'] + ' (' + w['equipment_criticality'] + ')'">
        <erp-status data-testid="wo-status" [status]="w['status']" [label]="'mnt.status.' + w['status'] | translate" />
      </erp-page-header>
      <div class="facts">
        <div class="erp-card"><span>{{ 'mnt.plannedDate' | translate }}</span><strong>{{ w['planned_date'] }}</strong></div>
        <div class="erp-card"><span>{{ 'mnt.permit' | translate }}</span><strong data-testid="wo-permit">{{ w['permit_number'] ?? '—' }} {{ w['lockout'] ? '🔒' : '' }}</strong></div>
        <div class="erp-card"><span>{{ 'mnt.hours' | translate }}</span><strong>{{ w['labour_hours'] }}</strong></div>
        <div class="erp-card"><span>{{ 'mnt.valuation' | translate }}</span><strong data-testid="wo-total">{{ money(w['total_cost']) }}</strong></div>
      </div>
      @if (editable()) {
        <section class="erp-card row">
          <input class="grow" [(ngModel)]="diagnosis" [placeholder]="'mnt.diagnosis' | translate" data-testid="wo-diagnosis" />
          <button mat-stroked-button (click)="post('diagnosis', { text: diagnosis })" data-testid="wo-diagnose"><mat-icon>troubleshoot</mat-icon>{{ 'mnt.diagnose' | translate }}</button>
        </section>
      }
      @if (w['diagnosis']) { <p data-testid="wo-diagnosis-view"><strong>{{ 'mnt.diagnosis' | translate }} :</strong> {{ w['diagnosis'] }} ({{ w['diagnosed_by'] }})</p> }
      @if (w['status'] === 'CREATED') {
        <section class="erp-card row">
          <input [(ngModel)]="technician" [placeholder]="'mnt.technician' | translate" data-testid="wo-tech" />
          <input type="number" [(ngModel)]="plannedHours" [placeholder]="'mnt.hours' | translate" data-testid="wo-tech-hours" />
          <button mat-flat-button (click)="release()" data-testid="wo-release"><mat-icon>event</mat-icon>{{ 'mnt.release' | translate }}</button>
        </section>
      }
      @if (w['status'] === 'CREATED' || w['status'] === 'RELEASED') {
        <section class="erp-card row">
          <input [(ngModel)]="permit" [placeholder]="'mnt.permitNumber' | translate" data-testid="wo-permit-number" />
          <label><input type="checkbox" [(ngModel)]="lockout" data-testid="wo-lockout" /> {{ 'mnt.lockout' | translate }}</label>
          <button mat-stroked-button (click)="post('permit', { permitNumber: permit, lockout })" data-testid="wo-permit-validate"><mat-icon>health_and_safety</mat-icon>{{ 'mnt.validatePermit' | translate }}</button>
          @if (w['status'] === 'RELEASED') {
            <button mat-flat-button (click)="post('start', {})" data-testid="wo-start"><mat-icon>play_arrow</mat-icon>{{ 'mnt.start' | translate }}</button>
          }
        </section>
      }
      <h2>{{ 'mnt.parts' | translate }}</h2>
      <table class="lines" data-testid="wo-parts">
        <tr><th>{{ 'pur.item' | translate }}</th><th>{{ 'mnt.planned' | translate }}</th><th>{{ 'mnt.issued' | translate }}</th><th>{{ 'fin.amount' | translate }}</th><th></th></tr>
        @for (p of list('parts'); track p['id']; let n = $index) {
          <tr data-testid="wo-part"><td>{{ itemCodes()[p['item_id'] + ''] ?? p['item_id'] }}</td><td>{{ p['qty_planned'] }}</td><td>{{ p['qty_issued'] }}</td>
            <td>{{ money(p['value']) }}</td>
            <td>@if (w['status'] === 'RELEASED' || w['status'] === 'IN_PROGRESS') {
              <input type="number" [(ngModel)]="issueQty[n]" [attr.data-testid]="'part-qty-' + n" />
              <button mat-stroked-button (click)="issue(p, n)" [attr.data-testid]="'part-issue-' + n"><mat-icon>outbox</mat-icon>{{ 'mnt.issue' | translate }}</button> }</td></tr>
        }
      </table>
      @if (editable()) {
        <section class="erp-card row">
          <input [(ngModel)]="partItem" [placeholder]="'pur.item' | translate" data-testid="wo-part-item" />
          <input type="number" [(ngModel)]="partQty" [placeholder]="'mnt.planned' | translate" data-testid="wo-part-qty" />
          <button mat-stroked-button (click)="addPart()" data-testid="wo-part-add"><mat-icon>add</mat-icon>{{ 'mnt.addPart' | translate }}</button>
        </section>
      }
      @if (w['status'] === 'IN_PROGRESS') {
        <h2>{{ 'mnt.execution' | translate }}</h2>
        <section class="erp-card row">
          <input type="number" [(ngModel)]="hours" [placeholder]="'mnt.hours' | translate" data-testid="wo-hours" />
          <button mat-stroked-button (click)="labour()" data-testid="wo-labour"><mat-icon>schedule</mat-icon>{{ 'mnt.recordHours' | translate }}</button>
          <textarea class="grow" [(ngModel)]="report" [placeholder]="'mnt.report' | translate" data-testid="wo-report"></textarea>
          <button mat-flat-button (click)="submit()" data-testid="wo-submit"><mat-icon>send</mat-icon>{{ 'mnt.submit' | translate }}</button>
        </section>
        <section class="erp-card row">
          <input [(ngModel)]="supplier" [placeholder]="'pur.supplier' | translate" data-testid="ext-supplier" />
          <input class="grow" [(ngModel)]="extDescription" [placeholder]="'mnt.service' | translate" data-testid="ext-description" />
          <input type="number" [(ngModel)]="extAmount" [placeholder]="'fin.amount' | translate" data-testid="ext-amount" />
          <select [(ngModel)]="extContract" data-testid="ext-contract">
            <option value="">{{ 'mnt.noContract' | translate }}</option>
            @for (c of contracts(); track c['id']) { <option [value]="c['id']">{{ c['code'] }} — {{ c['supplier_name'] }}</option> }
          </select>
          <button mat-stroked-button (click)="external()" data-testid="ext-add"><mat-icon>handshake</mat-icon>{{ 'mnt.addExternal' | translate }}</button>
        </section>
      }
      @if (list('externals').length) {
        <table class="lines" data-testid="wo-externals">
          <tr><th>{{ 'pur.supplier' | translate }}</th><th>{{ 'mnt.service' | translate }}</th><th>{{ 'fin.amount' | translate }}</th><th>DA</th><th>{{ 'mnt.report' | translate }}</th><th></th></tr>
          @for (x of list('externals'); track x['id']; let n = $index) {
            <tr><td>{{ x['supplier_name'] }}</td><td>{{ x['description'] }}</td><td>{{ money(x['amount']) }}</td><td>{{ x['requisition_number'] ?? '' }}</td>
              <td>@if (!x['report']) { <input [(ngModel)]="extReport[n]" [attr.data-testid]="'ext-report-' + n" />
                <button mat-button (click)="post2('externals/' + x['id'] + '/report', { text: extReport[n] })">{{ 'common.save' | translate }}</button> }
                @else { {{ x['report'] }} }</td>
              <td>@if (x['report'] && !x['validated_by']) { <button mat-stroked-button (click)="post2('externals/' + x['id'] + '/validate', {})" [attr.data-testid]="'ext-validate-' + n">{{ 'qua.validate' | translate }}</button> }
                @else if (x['validated_by']) { ✓ {{ x['validated_by'] }} }</td></tr>
          }
        </table>
      }
      @if (w['report']) { <p data-testid="wo-report-view"><strong>{{ 'mnt.report' | translate }} :</strong> {{ w['report'] }}</p> }
      @if (w['status'] === 'SUBMITTED') {
        <section class="erp-card row">
          <label><input type="checkbox" [(ngModel)]="noLoad" data-testid="acc-noload" /> {{ 'mnt.noLoadTest' | translate }}</label>
          <label><input type="checkbox" [(ngModel)]="load" data-testid="acc-load" /> {{ 'mnt.loadTest' | translate }}</label>
          <input class="grow" [(ngModel)]="comment" [placeholder]="'qua.comment' | translate" data-testid="acc-comment" />
          <button mat-flat-button (click)="post('acceptance', { noLoadOk: noLoad, loadOk: load, comment })" data-testid="wo-accept"><mat-icon>verified</mat-icon>{{ 'mnt.accept' | translate }}</button>
        </section>
      }
      @if (w['status'] === 'ACCEPTED') {
        <section class="erp-card row"><button mat-flat-button (click)="post('close', {})" data-testid="wo-close"><mat-icon>lock</mat-icon>{{ 'mnt.close' | translate }}</button></section>
      }
      <h2>{{ 'mnt.history' | translate }}</h2>
      <table class="lines" data-testid="wo-history">
        @for (h of list('history'); track h['id']) {
          <tr><td>{{ h['number'] }}</td><td>{{ 'mnt.kindOf.' + h['kind'] | translate }}</td><td>{{ h['title'] }}</td><td>{{ h['diagnosis'] ?? '' }}</td>
            <td>{{ 'mnt.status.' + h['status'] | translate }}</td></tr>
        }
      </table>
    }
  `,
  styles: QUA_STYLES,
})
export class WorkOrderDetail {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly lookup = inject(Lookup);
  protected readonly tabs = MNT_TABS;
  protected readonly money = amount;
  protected readonly w = signal<Row | null>(null);
  protected readonly itemCodes = signal<Record<string, string>>({});
  protected diagnosis = '';
  protected technician = '';
  protected plannedHours: number | null = 2;
  protected permit = '';
  protected lockout = true;
  protected issueQty: (number | null)[] = [];
  protected partItem = '';
  protected partQty: number | null = null;
  protected hours: number | null = null;
  protected report = '';
  protected supplier = '';
  protected extDescription = '';
  protected extAmount: number | null = null;
  protected extReport: string[] = [];
  protected extContract = '';
  protected readonly contracts = signal<Row[]>([]);
  protected noLoad = false;
  protected load = false;
  protected comment = '';

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.api.get<Row>(`maintenance/workorders/${id}`).subscribe({ next: (w) => this.show(w),
        error: (e) => this.notify.error(e) }));
    });
  }

  private show(w: Row): void {
    if (!this.w()) {
      this.api.get<Page<Row>>(`maintenance/companies/${w['company_id']}/contracts`, { status: 'ACTIVE', page: 0, size: 200 })
        .subscribe({ next: (p) => this.contracts.set(p.content), error: () => undefined });
    }
    this.w.set(w);
    for (const p of (w['parts'] as Row[]) ?? []) {
      const id = p['item_id'] as string;
      if (!this.itemCodes()[id]) {
        this.api.get<Row>(`masterdata/items/${id}`).subscribe({
          next: (i) => this.itemCodes.update((m) => ({ ...m, [id]: i['code'] as string })), error: () => undefined });
      }
    }
  }

  protected list(key: string): Row[] {
    return (this.w()?.[key] as Row[]) ?? [];
  }

  protected editable(): boolean {
    return ['CREATED', 'RELEASED', 'IN_PROGRESS'].includes(String(this.w()?.['status']));
  }

  post(action: string, body: Row): void {
    this.post2(`workorders/${this.id()}/${action}`, body);
  }

  post2(path: string, body: Row): void {
    this.api.post<Row>(`maintenance/${path}`, body).subscribe({ next: (w) => this.show(w), error: (e) => this.notify.error(e) });
  }

  release(): void {
    this.api.post<Row>(`maintenance/workorders/${this.id()}/release`, [{ technician: this.technician, date: null,
      hours: this.plannedHours }]).subscribe({ next: (w) => this.show(w), error: (e) => this.notify.error(e) });
  }

  issue(p: Row, n: number): void {
    this.post2(`wo-parts/${p['id']}/issue`, { itemId: p['item_id'], qty: this.issueQty[n] });
  }

  async addPart(): Promise<void> {
    const itemId = await this.lookup.item(this.partItem);
    this.post('parts', { itemId, qty: this.partQty });
  }

  labour(): void {
    this.post('labour', { technician: null, date: null, hours: this.hours });
    this.hours = null;
  }

  submit(): void {
    this.post('submit', { report: this.report, unusedParts: [] });
  }

  async external(): Promise<void> {
    const supplierId = await this.lookup.partner(this.supplier);
    this.post('externals', { supplierId, description: this.extDescription, amount: this.extAmount, requisitionId: null,
      contractId: this.extContract || null });
  }
}
