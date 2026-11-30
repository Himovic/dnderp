import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatTableModule } from '@angular/material/table';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { AdminNav } from './admin-nav';

interface Rule {
  code: string;
  process: string;
  description: string;
  permissionA: string;
  permissionB: string;
  severity: string;
  active: boolean;
}

interface Override {
  id: string;
  ruleCodes: string;
  justification: string;
  status: string;
  requestedBy: string;
  decidedBy: string | null;
}

/** SoD matrix (section 5) and pending overrides. */
@Component({
  selector: 'erp-sod',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, MatTableModule, MatButtonModule, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1>{{ 'admin.sod' | translate }}</h1>
    <h2>{{ 'admin.overrides' | translate }}</h2>
    @for (o of overrides(); track o.id) {
      <p data-testid="override">
        <strong>{{ o.ruleCodes }}</strong> — {{ o.justification }} ({{ o.requestedBy }}) : {{ o.status }}
        @if (o.status === 'PENDING') {
          <button mat-button (click)="decide(o, true)">{{ 'inbox.approve' | translate }}</button>
          <button mat-button (click)="decide(o, false)">{{ 'inbox.reject' | translate }}</button>
        }
      </p>
    }
    <h2>{{ 'admin.sodMatrix' | translate }}</h2>
    <table mat-table [dataSource]="rules()" data-testid="sod-rules">
      <ng-container matColumnDef="code"><th mat-header-cell *matHeaderCellDef>Code</th>
        <td mat-cell *matCellDef="let r">{{ r.code }}</td></ng-container>
      <ng-container matColumnDef="description"><th mat-header-cell *matHeaderCellDef>{{ 'field.description' | translate }}</th>
        <td mat-cell *matCellDef="let r">{{ r.description }}</td></ng-container>
      <ng-container matColumnDef="pair"><th mat-header-cell *matHeaderCellDef>A × B</th>
        <td mat-cell *matCellDef="let r"><code>{{ r.permissionA }}</code> × <code>{{ r.permissionB }}</code></td></ng-container>
      <ng-container matColumnDef="severity"><th mat-header-cell *matHeaderCellDef>{{ 'field.severity' | translate }}</th>
        <td mat-cell *matCellDef="let r">{{ r.severity }}</td></ng-container>
      <tr mat-header-row *matHeaderRowDef="cols"></tr>
      <tr mat-row *matRowDef="let r; columns: cols"></tr>
    </table>
  `,
})
export class Sod {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly rules = signal<Rule[]>([]);
  protected readonly overrides = signal<Override[]>([]);
  protected readonly cols = ['code', 'description', 'pair', 'severity'];

  constructor() {
    this.load();
  }

  load(): void {
    this.api.get<Rule[]>('platform/sod/rules').subscribe({ next: (r) => this.rules.set(r), error: (e) => this.notify.error(e) });
    this.api.get<Override[]>('platform/sod/overrides').subscribe({ next: (o) => this.overrides.set(o), error: () => undefined });
  }

  decide(o: Override, approve: boolean): void {
    this.api.post(`platform/sod/overrides/${o.id}/decision`, { approve, comment: '' }).subscribe({
      next: () => this.load(),
      error: (e) => this.notify.error(e),
    });
  }
}
