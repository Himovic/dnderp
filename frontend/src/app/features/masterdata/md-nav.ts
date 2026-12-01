import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

@Component({
  selector: 'erp-md-nav',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatTabsModule, RouterLink, RouterLinkActive, TranslatePipe],
  template: `
    <nav mat-tab-nav-bar [tabPanel]="panel" mat-stretch-tabs="false" mat-align-tabs="start">
      @for (t of tabs; track t) {
        <a mat-tab-link [routerLink]="'/masterdata/' + t" routerLinkActive #rla="routerLinkActive"
           [active]="rla.isActive" [attr.data-testid]="'md-tab-' + t">{{ 'md.' + t | translate }}</a>
      }
    </nav>
    <mat-tab-nav-panel #panel />
  `,
})
export class MdNav {
  protected readonly tabs = ['items', 'partners', 'logistics', 'governance'];
}
