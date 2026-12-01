import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { catchError, of } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';
import { CurrentUser, PlatformApi } from '../../core/api/platform-api';
import { CompanyContext } from '../../core/context/company-context';
import { LanguageService } from '../../core/i18n/language.service';
import { KpiCard } from '../../shared/kpi-card';
import { DOMAIN_GROUPS } from '../domains';

/** Dashboard: greeting, key indicators of the day, quick access to every domain, session details. */
@Component({
  selector: 'erp-home',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [KpiCard, MatIconModule, RouterLink, TranslatePipe],
  template: `
    <section class="hero erp-card">
      <div>
        <p class="eyebrow">{{ today }}</p>
        <h1>{{ 'home.greeting' | translate: { name: firstName() } }}</h1>
        <p class="sub">{{ company.current()?.name ?? '' }}</p>
      </div>
      <mat-icon class="hero-icon">insights</mat-icon>
    </section>

    <section class="kpis">
      <erp-kpi-card icon="task_alt" [label]="'home.kpi.tasks' | translate" [value]="tasks()" link="/inbox"
                    tone="warn" testId="kpi-tasks" />
      <erp-kpi-card icon="notifications" [label]="'home.kpi.notifications' | translate" [value]="notifications()"
                    link="/inbox" testId="kpi-notifications" />
      <erp-kpi-card icon="shopping_cart" [label]="'home.kpi.orders' | translate" [value]="orders()"
                    link="/purchasing/orders" tone="ok" testId="kpi-orders" />
      <erp-kpi-card icon="warning" [label]="'home.kpi.alerts' | translate" [value]="alerts()"
                    link="/purchasing/alerts" tone="ko" testId="kpi-alerts" />
    </section>

    <div class="grid">
      <section class="erp-card">
        <h2>{{ 'home.quickAccess' | translate }}</h2>
        <div class="tiles">
          @for (d of domains; track d.key) {
            <a class="tile" [routerLink]="'/' + d.key">
              <span class="tile-icon"><mat-icon>{{ d.icon }}</mat-icon></span>
              <span>{{ 'domain.' + d.key | translate }}</span>
            </a>
          }
        </div>
      </section>
      <section class="erp-card session">
        <h2>{{ 'home.session' | translate }}</h2>
        @if (me(); as user) {
          <p data-testid="me-username"><strong>{{ user.displayName }}</strong> ({{ user.username }})</p>
          <div class="roles" [attr.aria-label]="'home.roles' | translate">
            @for (role of user.roles; track role) {
              <span class="erp-status info" data-testid="me-role">{{ 'role.' + role | translate }}</span>
            }
          </div>
        } @else if (me() === null) {
          <p data-testid="me-error">{{ 'home.apiUnavailable' | translate }}</p>
        } @else {
          <p>{{ 'common.loading' | translate }}</p>
        }
      </section>
    </div>
  `,
  styles: `
    .hero { display: flex; align-items: center; justify-content: space-between; padding: 26px 30px;
      background: radial-gradient(circle at 85% 20%, rgb(255 255 255 / 18%), transparent 40%),
        linear-gradient(120deg, #0b57a3 0%, #1565c0 45%, #00897b 100%); color: #fff; border: 0; }
    .hero h1 { margin: 2px 0; font-size: 26px; }
    .eyebrow { margin: 0; font-size: 13px; opacity: 0.8; text-transform: capitalize; }
    .sub { margin: 0; opacity: 0.85; }
    .hero-icon { width: 72px; height: 72px; font-size: 72px; opacity: 0.4; }
    .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 16px; margin: 20px 0; }
    .grid { display: grid; grid-template-columns: 2fr 1fr; gap: 16px; align-items: start; }
    .grid h2 { margin-top: 0; }
    .tiles { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 10px; }
    .tile { display: flex; align-items: center; gap: 10px; padding: 10px; border-radius: 12px; color: inherit;
      text-decoration: none; font-size: 13px; font-weight: 500; border: 1px solid var(--mat-sys-outline-variant); }
    .tile:hover { background: var(--erp-neutral-bg); }
    .tile-icon { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 10px;
      background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); flex: none; }
    .roles { display: flex; flex-wrap: wrap; gap: 8px; }
    @media (max-width: 1000px) { .grid { grid-template-columns: 1fr; } }
  `,
})
export class Home {
  private readonly api = inject(PlatformApi);
  private readonly client = inject(ApiClient);
  protected readonly company = inject(CompanyContext);
  protected readonly domains = DOMAIN_GROUPS.flatMap((g) => g.domains);
  private readonly language = inject(LanguageService);
  protected readonly today = new Date().toLocaleDateString(this.language.current() === 'ar' ? 'ar-DZ' : this.language.current(),
    { weekday: 'long', day: 'numeric', month: 'long' });
  /** undefined = loading, null = error */
  protected readonly me = toSignal<CurrentUser | null | undefined>(
    this.api.me().pipe(catchError(() => of(null))),
    { initialValue: undefined },
  );
  protected readonly firstName = computed(() => (this.me()?.displayName ?? '').split(' ')[0]);
  protected readonly tasks = signal<number | null>(null);
  protected readonly notifications = signal<number | null>(null);
  protected readonly orders = signal<number | null>(null);
  protected readonly alerts = signal<number | null>(null);

  constructor() {
    this.client.get<Page<unknown>>('platform/workflow/inbox', { size: 1 })
      .subscribe({ next: (p) => this.tasks.set(p.totalElements), error: () => undefined });
    this.client.get<{ unread: number }>('platform/notifications/unread-count')
      .subscribe({ next: (r) => this.notifications.set(r.unread), error: () => undefined });
    effect(() => {
      const id = this.company.current()?.id;
      if (!id) {
        return;
      }
      untracked(() => {
        this.client.get<Page<unknown>>(`purchasing/companies/${id}/orders`, { status: 'ISSUED', size: 1 })
          .subscribe({ next: (p) => this.orders.set(p.totalElements), error: () => undefined });
        this.client.get<unknown[]>(`purchasing/companies/${id}/alerts`)
          .subscribe({ next: (a) => this.alerts.set(a.length), error: () => undefined });
      });
    });
  }
}
