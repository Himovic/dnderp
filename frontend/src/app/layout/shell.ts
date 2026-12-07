import { Dir } from '@angular/cdk/bidi';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSelectModule } from '@angular/material/select';
import { MatBadgeModule } from '@angular/material/badge';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged, filter, switchMap } from 'rxjs';
import { ThemeService } from '../core/theme/theme.service';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '../core/auth/auth.service';
import { AppConfigService } from '../core/config/app-config';
import { CompanyContext } from '../core/context/company-context';
import { ApiClient } from '../core/api/api-client';
import { Language, LanguageService, SUPPORTED_LANGUAGES } from '../core/i18n/language.service';
import { DOMAIN_GROUPS } from '../features/domains';

interface SearchHit {
  entityType: string;
  id: string;
  label: string;
  detail: string;
  link: string;
}

@Component({
  selector: 'erp-shell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    Dir, RouterOutlet, RouterLink, RouterLinkActive, TranslatePipe,
    MatSidenavModule, MatIconModule, MatButtonModule, MatMenuModule,
    MatTooltipModule, MatSelectModule, MatBadgeModule, MatAutocompleteModule,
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
  protected readonly theme = inject(ThemeService);
  private readonly router = inject(Router);
  /** Phones and handheld terminals: the menu becomes an overlay drawer, closed by default. */
  private readonly compactQuery = window.matchMedia('(max-width: 720px)');
  protected readonly compact = signal(this.compactQuery.matches);
  protected readonly navOpen = signal(!this.compactQuery.matches && localStorage.getItem('erp.nav') !== 'rail');
  protected readonly query = signal('');
  protected readonly hits = signal<SearchHit[]>([]);
  private readonly queries = new Subject<string>();
  protected readonly initials = computed(() => (this.auth.displayName() ?? '?').split(/\s+/).filter((w) => w)
    .slice(0, 2).map((w) => w[0].toUpperCase()).join(''));
  protected readonly company = inject(CompanyContext);
  protected readonly unread = signal(0);
  protected readonly build = signal<{ version: string; environment: string; commit: string | null } | null>(null);

  constructor() {
    const onResize = (e: MediaQueryListEvent): void => {
      this.compact.set(e.matches);
      this.navOpen.set(!e.matches && localStorage.getItem('erp.nav') !== 'rail');
    };
    this.compactQuery.addEventListener('change', onResize);
    inject(DestroyRef).onDestroy(() => this.compactQuery.removeEventListener('change', onResize));
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd && this.compact()))
      .subscribe(() => this.navOpen.set(false));
    this.company.load();
    const api = inject(ApiClient);
    api.get<{ version: string; environment: string; commit: string | null }>('platform/public/info')
      .subscribe({ next: (i) => this.build.set(i), error: () => undefined });
    api.get<{ unread: number }>('platform/notifications/unread-count')
      .subscribe({ next: (r) => this.unread.set(r.unread), error: () => undefined });
    this.queries.pipe(debounceTime(250), distinctUntilChanged(), filter((q) => q.trim().length >= 2),
      switchMap((q) => api.get<SearchHit[]>('platform/search', { q, limit: 12 })))
      .subscribe({ next: (h) => this.hits.set(h), error: () => this.hits.set([]) });
  }

  protected toggleNav(): void {
    this.navOpen.set(!this.navOpen());
    if (!this.compact()) {
      localStorage.setItem('erp.nav', this.navOpen() ? 'full' : 'rail');
    }
  }

  protected search(q: string): void {
    this.query.set(q);
    this.queries.next(q);
  }

  protected open(hit: SearchHit): void {
    this.query.set('');
    this.hits.set([]);
    if (hit.link) {
      this.router.navigateByUrl(hit.link);
    }
  }

  protected switchLanguage(lang: Language): void {
    this.language.use(lang);
  }
}
