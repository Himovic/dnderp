import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { AdminNav } from './admin-nav';

export interface UserRow {
  username: string;
  displayName: string;
  email: string | null;
  validFrom: string;
  validTo: string | null;
  active: boolean;
  lastLoginAt: string | null;
}

@Component({
  selector: 'erp-users',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, DataTable, MatFormFieldModule, MatInputModule, FormsModule, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1>{{ 'admin.users' | translate }}</h1>
    <mat-form-field appearance="outline">
      <mat-label>{{ 'common.search' | translate }}</mat-label>
      <input matInput [ngModel]="q()" (ngModelChange)="q.set($event)" data-testid="users-search" />
    </mat-form-field>
    <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="q()" testId="users-table"
                    (rowClick)="open($event)" />
  `,
})
export class Users {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  protected readonly q = signal('');
  protected readonly columns: Column<UserRow>[] = [
    { key: 'username', label: 'field.username', value: (u) => u.username },
    { key: 'displayName', label: 'field.name', value: (u) => u.displayName },
    { key: 'validTo', label: 'field.validTo', value: (u) => u.validTo ?? '—' },
    { key: 'active', label: 'field.active', value: (u) => (u.active ? '✓' : '✗') },
    { key: 'lastLoginAt', label: 'field.lastLogin', value: (u) => u.lastLoginAt?.substring(0, 16) ?? '—' },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<UserRow>>('platform/users', { q: this.q(), page: r.page, size: r.size });

  open(u: UserRow): void {
    this.router.navigate(['/admin/users', u.username]);
  }
}
