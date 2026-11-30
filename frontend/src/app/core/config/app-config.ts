import { Injectable, signal } from '@angular/core';

/** Runtime configuration loaded from /config.json (written at container start, never built in). */
export interface AppConfig {
  apiUrl: string;
  oidcIssuer: string;
  oidcClientId: string;
  requireHttps: boolean;
  environment: 'DEV' | 'TEST' | 'PROD' | string;
}

const DEFAULT_CONFIG: AppConfig = {
  apiUrl: 'http://localhost:8080',
  oidcIssuer: 'http://localhost:8180/realms/dd-erp',
  oidcClientId: 'dd-erp-web',
  requireHttps: false,
  environment: 'DEV',
};

@Injectable({ providedIn: 'root' })
export class AppConfigService {
  private readonly config = signal<AppConfig>(DEFAULT_CONFIG);

  get value(): AppConfig {
    return this.config();
  }

  async load(): Promise<void> {
    try {
      const response = await fetch('/config.json', { cache: 'no-store' });
      if (response.ok) {
        this.config.set({ ...DEFAULT_CONFIG, ...((await response.json()) as Partial<AppConfig>) });
      }
    } catch {
      // Keep defaults (local development with `ng serve`).
    }
  }
}
