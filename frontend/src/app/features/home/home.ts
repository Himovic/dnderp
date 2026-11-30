import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
import { TranslatePipe } from '@ngx-translate/core';
import { catchError, of } from 'rxjs';
import { CurrentUser, PlatformApi } from '../../core/api/platform-api';

@Component({
  selector: 'erp-home',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatCardModule, MatChipsModule, TranslatePipe],
  template: `
    <h1>{{ 'home.welcome' | translate }}</h1>
    <mat-card appearance="outlined">
      <mat-card-header>
        <mat-card-title>{{ 'home.session' | translate }}</mat-card-title>
      </mat-card-header>
      <mat-card-content>
        @if (me(); as user) {
          <p data-testid="me-username">{{ user.displayName }} ({{ user.username }})</p>
          <mat-chip-set [attr.aria-label]="'home.roles' | translate">
            @for (role of user.roles; track role) {
              <mat-chip data-testid="me-role">{{ 'role.' + role | translate }}</mat-chip>
            }
          </mat-chip-set>
        } @else if (me() === null) {
          <p data-testid="me-error">{{ 'home.apiUnavailable' | translate }}</p>
        } @else {
          <p>{{ 'common.loading' | translate }}</p>
        }
      </mat-card-content>
    </mat-card>
  `,
})
export class Home {
  private readonly api = inject(PlatformApi);
  /** undefined = loading, null = error */
  protected readonly me = toSignal<CurrentUser | null | undefined>(
    this.api.me().pipe(catchError(() => of(null))),
    { initialValue: undefined },
  );
}
