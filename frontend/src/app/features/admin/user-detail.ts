import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatListModule } from '@angular/material/list';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';
import { AdminNav } from './admin-nav';

interface Assignment {
  id: string;
  roleCode: string;
  scopeType: string;
  scopeValue: string;
  validFrom: string;
  validTo: string | null;
  sodOverrideId: string | null;
}

interface Conflict {
  ruleCode: string;
  description: string;
  severity: 'BLOCK' | 'ALERT';
  rolesA: string[];
  rolesB: string[];
}

interface Role {
  code: string;
  labelFr: string;
}

/** User account: role assignments with live segregation-of-duties simulation. */
@Component({
  selector: 'erp-user-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, MatCardModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatListModule, FormsModule, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1 data-testid="user-title">{{ username }}</h1>
    <mat-card appearance="outlined">
      <mat-card-header><mat-card-title>{{ 'admin.assignments' | translate }}</mat-card-title></mat-card-header>
      <mat-card-content>
        <mat-list>
          @for (a of assignments(); track a.id) {
            <mat-list-item data-testid="assignment">
              <span matListItemTitle>{{ 'role.' + a.roleCode | translate }} ({{ a.roleCode }})</span>
              <span matListItemLine>{{ a.scopeType }} / {{ a.scopeValue }} · {{ a.validFrom }} → {{ a.validTo ?? '∞' }}
                @if (a.sodOverrideId) { · {{ 'admin.withOverride' | translate }} }</span>
              <button mat-button matListItemMeta (click)="revoke(a)">{{ 'admin.revoke' | translate }}</button>
            </mat-list-item>
          }
        </mat-list>
        <div class="assign">
          <mat-form-field appearance="outline">
            <mat-label>{{ 'admin.role' | translate }}</mat-label>
            <mat-select [ngModel]="roleCode()" (ngModelChange)="pick($event)" data-testid="assign-role">
              @for (r of roles(); track r.code) {
                <mat-option [value]="r.code">{{ 'role.' + r.code | translate }} ({{ r.code }})</mat-option>
              }
            </mat-select>
          </mat-form-field>
          <button mat-flat-button (click)="assign()" [disabled]="!roleCode() || blocking()" data-testid="assign-submit">
            {{ 'admin.assign' | translate }}
          </button>
        </div>
        @for (c of conflicts(); track c.ruleCode) {
          <p [class]="c.severity === 'BLOCK' ? 'block' : 'alert'" data-testid="sod-conflict">
            <strong>{{ c.ruleCode }}</strong> ({{ c.severity }}) — {{ c.description }}
            [{{ c.rolesA.join(', ') }} × {{ c.rolesB.join(', ') }}]
          </p>
        }
      </mat-card-content>
    </mat-card>
  `,
  styles: `
    .assign { display: flex; gap: 12px; align-items: center; margin-top: 12px; }
    .block { color: #b00020; }
    .alert { color: #b26a00; }
  `,
})
export class UserDetail {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly username = inject(ActivatedRoute).snapshot.paramMap.get('username') ?? '';
  protected readonly assignments = signal<Assignment[]>([]);
  protected readonly roles = signal<Role[]>([]);
  protected readonly roleCode = signal<string | null>(null);
  protected readonly conflicts = signal<Conflict[]>([]);
  protected readonly blocking = signal(false);

  constructor() {
    this.load();
    this.api.get<Role[]>('platform/roles').subscribe({ next: (r) => this.roles.set(r), error: () => undefined });
  }

  load(): void {
    this.api.get<Assignment[]>(`platform/users/${this.username}/assignments`).subscribe({
      next: (a) => this.assignments.set(a),
      error: (e) => this.notify.error(e),
    });
  }

  pick(code: string): void {
    this.roleCode.set(code);
    this.api.get<Conflict[]>(`platform/users/${this.username}/assignments/simulate`, { roleCode: code }).subscribe({
      next: (c) => {
        this.conflicts.set(c);
        this.blocking.set(c.some((x) => x.severity === 'BLOCK'));
      },
      error: (e) => this.notify.error(e),
    });
  }

  assign(): void {
    this.api.post(`platform/users/${this.username}/assignments`, {
      roleCode: this.roleCode(), scopeType: 'GLOBAL', scopeValue: '*',
    }).subscribe({
      next: () => {
        this.notify.ok('admin.assigned');
        this.conflicts.set([]);
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }

  revoke(a: Assignment): void {
    const reason = prompt('Motif / السبب / Reason');
    if (!reason) {
      return;
    }
    this.api.delete(`platform/assignments/${a.id}`, { reason }).subscribe({
      next: () => this.load(),
      error: (e) => this.notify.error(e),
    });
  }
}
