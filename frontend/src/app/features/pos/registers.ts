import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { Row } from './pos.routes';

/** Shop registers: open a session (float) or resume the open one; sessions to validate (Z). */
@Component({
  selector: 'erp-registers',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, DataTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-page-header [title]="'pos.registers' | translate" icon="point_of_sale" [subtitle]="'pos.registersHint' | translate" />
    <div class="grid">
      @for (r of registers(); track r['id']) {
        <div class="erp-card reg" data-testid="register">
          <strong>{{ r['code'] }}</strong><span>{{ r['name'] }} · {{ r['location_code'] }}</span>
          @if (r['open_session']) {
            <button mat-flat-button (click)="go($any(r['open_session']))" data-testid="register-resume">{{ 'pos.resume' | translate }}</button>
          } @else {
            <input type="number" [(ngModel)]="floats[$any(r['id'])]" [placeholder]="'pos.float' | translate" data-testid="register-float" />
            <button mat-flat-button (click)="open(r)" data-testid="register-open"><mat-icon>lock_open</mat-icon>{{ 'pos.open' | translate }}</button>
          }
        </div>
      }
    </div>
    <h2>{{ 'pos.sessions' | translate }}</h2>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="pos-sessions" (rowClick)="go($any($event['id']))" />
    }
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 12px; margin-bottom: 16px; }
    .reg { display: flex; flex-direction: column; gap: 8px; padding: 16px; }
    .reg input { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant); background: transparent; color: inherit; }`,
})
export class Registers {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly registers = signal<Row[]>([]);
  protected readonly key = computed(() => this.company.current()?.id);
  protected floats: Record<string, number> = {};
  protected readonly columns: Column<Row>[] = [
    { key: 'number', label: 'fin.number', value: (s) => s['number'] as string },
    { key: 'register', label: 'pos.register', value: (s) => s['register_code'] as string },
    { key: 'cashier', label: 'pos.cashier', value: (s) => s['cashier'] as string },
    { key: 'opened', label: 'pos.openedAt', value: (s) => String(s['opened_at'] ?? '').substring(0, 16).replace('T', ' ') },
    { key: 'variance', label: 'pos.variance', value: (s) => amount(s['variance']) },
    { key: 'status', label: 'field.status', value: (s) => this.translate.instant('pos.status.' + s['status']),
      status: (s) => String(s['status']) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>(`pos/companies/${this.company.current()?.id}/sessions`, { page: r.page, size: r.size });

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        untracked(() => this.api.get<Row[]>(`pos/companies/${c.id}/registers`).subscribe({
          next: (r) => this.registers.set(r), error: (e) => this.notify.error(e) }));
      }
    });
  }

  open(r: Row): void {
    this.api.post<Row>(`pos/registers/${r['id']}/sessions`, { amount: this.floats[r['id'] as string] ?? 0 }).subscribe({
      next: (s) => this.go(s['id'] as string), error: (e) => this.notify.error(e) });
  }

  go(id: string): void {
    this.router.navigate(['/pos/sessions', id]);
  }
}
