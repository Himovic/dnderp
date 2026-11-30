import { Injectable, computed, inject, signal } from '@angular/core';
import { AuthConfig, OAuthService } from 'angular-oauth2-oidc';
import { AppConfigService } from '../config/app-config';

interface IdClaims {
  preferred_username?: string;
  name?: string;
  email?: string;
}

/** OpenID Connect session with Keycloak (authorization code flow + PKCE, refresh tokens). */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oauth = inject(OAuthService);
  private readonly config = inject(AppConfigService);

  private readonly claims = signal<IdClaims | null>(null);
  readonly authenticated = computed(() => this.claims() !== null);
  readonly displayName = computed(() => this.claims()?.name ?? this.claims()?.preferred_username ?? '');
  readonly username = computed(() => this.claims()?.preferred_username ?? '');

  async init(): Promise<void> {
    const cfg = this.config.value;
    const authConfig: AuthConfig = {
      issuer: cfg.oidcIssuer,
      clientId: cfg.oidcClientId,
      redirectUri: window.location.origin + '/',
      postLogoutRedirectUri: window.location.origin + '/',
      responseType: 'code',
      scope: 'openid profile email',
      requireHttps: cfg.requireHttps,
      useSilentRefresh: false,
      sessionChecksEnabled: false,
      clearHashAfterLogin: true,
    };
    this.oauth.configure(authConfig);
    this.oauth.setupAutomaticSilentRefresh();
    this.oauth.events.subscribe(() => this.refreshClaims());
    try {
      await this.oauth.loadDiscoveryDocumentAndTryLogin();
    } catch (e) {
      console.error('OIDC discovery failed', e);
    }
    this.refreshClaims();
  }

  login(targetUrl?: string): void {
    this.oauth.initCodeFlow(targetUrl ?? window.location.pathname);
  }

  logout(): void {
    this.oauth.logOut();
  }

  accessToken(): string | null {
    return this.oauth.hasValidAccessToken() ? this.oauth.getAccessToken() : null;
  }

  private refreshClaims(): void {
    const valid = this.oauth.hasValidAccessToken();
    this.claims.set(valid ? ((this.oauth.getIdentityClaims() as IdClaims) ?? {}) : null);
  }
}
