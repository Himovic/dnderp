import { DOCUMENT } from '@angular/common';
import { Injectable, computed, inject, signal } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';

export type Language = 'fr' | 'ar' | 'en';

export const SUPPORTED_LANGUAGES: readonly Language[] = ['fr', 'ar', 'en'];
const RTL_LANGUAGES: readonly Language[] = ['ar'];
const STORAGE_KEY = 'dd-erp.lang';

/** Current UI language (French by default) and text direction (Arabic is fully right-to-left). */
@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly translate = inject(TranslateService);
  private readonly document = inject(DOCUMENT);

  readonly current = signal<Language>('fr');
  readonly direction = computed(() => (RTL_LANGUAGES.includes(this.current()) ? 'rtl' : 'ltr'));

  init(): void {
    this.translate.addLangs([...SUPPORTED_LANGUAGES]);
    this.translate.setFallbackLang('fr');
    const stored = this.readStored();
    this.use(stored ?? 'fr');
  }

  use(lang: Language): void {
    this.current.set(lang);
    this.translate.use(lang);
    const html = this.document.documentElement;
    html.lang = lang;
    html.dir = this.direction();
    try {
      localStorage.setItem(STORAGE_KEY, lang);
    } catch {
      // storage unavailable (private mode)
    }
  }

  private readStored(): Language | null {
    try {
      const value = localStorage.getItem(STORAGE_KEY) as Language | null;
      return value && SUPPORTED_LANGUAGES.includes(value) ? value : null;
    } catch {
      return null;
    }
  }
}
