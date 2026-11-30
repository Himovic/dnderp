import { Dir } from '@angular/cdk/bidi';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSelectModule } from '@angular/material/select';
import { MatBadgeModule } from '@angular/material/badge';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '../core/auth/auth.service';
import { AppConfigService } from '../core/config/app-config';
import { CompanyContext } from '../core/context/company-context';
import { ApiClient } from '../core/api/api-client';
import { Language, LanguageService, SUPPORTED_LANGUAGES } from '../core/i18n/language.service';
import { DOMAIN_GROUPS } from '../features/domains';

@Component({
  selector: 'erp-shell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    Dir, RouterOutlet, RouterLink, RouterLinkActive, TranslatePipe,
    MatToolbarModule, MatSidenavModule, MatListModule, MatIconModule, MatButtonModule, MatMenuModule,
    MatTooltipModule, MatSelectModule, MatBadgeModule,
  ],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly auth = inject(AuthService);
  protected readonly language = inject(LanguageService);
  protected readonly environment = inject(AppConfigService).value.environment;
  protected readonly groups = DOMAIN_GROUPS;
  protected readonly languages = SUPPORTED_LANGUAGES;
  protected readonly navOpen = signal(true);
  protected readonly company = inject(CompanyContext);
  protected readonly unread = signal(0);

  constructor() {
    this.company.load();
    inject(ApiClient).get<{ unread: number }>('platform/notifications/unread-count')
      .subscribe({ next: (r) => this.unread.set(r.unread), error: () => undefined });
  }

  protected switchLanguage(lang: Language): void {
    this.language.use(lang);
  }
}
