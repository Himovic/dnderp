import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatChipsModule } from '@angular/material/chips';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { AdminNav } from './admin-nav';

interface Role {
  code: string;
  labelFr: string;
  mfaRequired: boolean;
  active: boolean;
  patterns: string[];
}

@Component({
  selector: 'erp-roles',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AdminNav, MatExpansionModule, MatChipsModule, TranslatePipe],
  template: `
    <erp-admin-nav />
    <h1>{{ 'admin.roles' | translate }}</h1>
    <mat-accordion>
      @for (r of roles(); track r.code) {
        <mat-expansion-panel data-testid="role">
          <mat-expansion-panel-header>
            <mat-panel-title>{{ 'role.' + r.code | translate }}</mat-panel-title>
            <mat-panel-description>{{ r.code }} @if (r.mfaRequired) { · MFA }</mat-panel-description>
          </mat-expansion-panel-header>
          <mat-chip-set>
            @for (p of r.patterns; track p) { <mat-chip>{{ p }}</mat-chip> }
          </mat-chip-set>
        </mat-expansion-panel>
      }
    </mat-accordion>
  `,
})
export class Roles {
  protected readonly roles = signal<Role[]>([]);

  constructor() {
    inject(ApiClient).get<Role[]>('platform/roles').subscribe({ next: (r) => this.roles.set(r), error: () => undefined });
  }
}
