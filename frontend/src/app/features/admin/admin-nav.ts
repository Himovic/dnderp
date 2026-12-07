import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

/** Tabs shared by the administration screens. */
@Component({
  selector: 'erp-admin-nav',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatTabsModule, RouterLink, RouterLinkActive, TranslatePipe],
  template: `
    <nav mat-tab-nav-bar [tabPanel]="panel" mat-stretch-tabs="false" mat-align-tabs="start">
      @for (t of tabs; track t) {
        <a mat-tab-link [routerLink]="'/admin/' + t" routerLinkActive #rla="routerLinkActive" [active]="rla.isActive"
           [attr.data-testid]="'admin-tab-' + t">{{ 'admin.' + t | translate }}</a>
      }
    </nav>
    <mat-tab-nav-panel #panel />
  `,
})
export class AdminNav {
  protected readonly tabs = ['users', 'roles', 'sod', 'audit', 'security', 'operations', 'imports', 'console'];
}
