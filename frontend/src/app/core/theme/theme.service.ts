import { Injectable, signal } from '@angular/core';

const STORAGE_KEY = 'erp.theme';

/** Light / dark colour scheme: user choice persisted locally, system preference by default. */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  readonly dark = signal(false);

  constructor() {
    const stored = typeof localStorage === 'undefined' ? null : localStorage.getItem(STORAGE_KEY);
    const prefersDark = typeof window !== 'undefined' && window.matchMedia?.('(prefers-color-scheme: dark)').matches;
    this.apply(stored ? stored === 'dark' : !!prefersDark);
  }

  toggle(): void {
    this.apply(!this.dark());
    localStorage.setItem(STORAGE_KEY, this.dark() ? 'dark' : 'light');
  }

  private apply(dark: boolean): void {
    this.dark.set(dark);
    document.documentElement.classList.toggle('dark', dark);
  }
}
