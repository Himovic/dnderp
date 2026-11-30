import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatCardModule } from '@angular/material/card';
import { ActivatedRoute } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

/** Landing page of a feature area whose screens are delivered in a later phase. */
@Component({
  selector: 'erp-module-placeholder',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatCardModule, TranslatePipe],
  template: `
    @if (data(); as d) {
      <h1 data-testid="module-title">{{ 'domain.' + d['domain'] | translate }}</h1>
      <mat-card appearance="outlined">
        <mat-card-content>{{ 'placeholder.plannedPhase' | translate: { phase: d['phase'] } }}</mat-card-content>
      </mat-card>
    }
  `,
})
export class ModulePlaceholder {
  protected readonly data = toSignal(inject(ActivatedRoute).data);
}
