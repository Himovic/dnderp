import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

/** Tab navigation of a feature area: `/<base>/<tab>` links labelled `<prefix>.<tab>`. */
@Component({
  selector: 'erp-tab-nav',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatTabsModule, RouterLink, RouterLinkActive, TranslatePipe],
  template: `
    <nav mat-tab-nav-bar [tabPanel]="panel" mat-stretch-tabs="false" mat-align-tabs="start">
      @for (t of tabs(); track t) {
        <a mat-tab-link [routerLink]="'/' + base() + '/' + t" routerLinkActive #rla="routerLinkActive"
           [active]="rla.isActive" [attr.data-testid]="base() + '-tab-' + t">{{ prefix() + '.' + t | translate }}</a>
      }
    </nav>
    <mat-tab-nav-panel #panel />
  `,
})
export class TabNav {
  readonly base = input.required<string>();
  readonly prefix = input.required<string>();
  readonly tabs = input.required<string[]>();
}
