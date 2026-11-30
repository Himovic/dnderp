import { TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { LanguageService } from './language.service';

describe('LanguageService', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideTranslateService({ fallbackLang: 'fr' })] });
  });

  it('defaults to French, left-to-right', () => {
    const service = TestBed.inject(LanguageService);
    service.init();
    expect(service.current()).toBe('fr');
    expect(document.documentElement.dir).toBe('ltr');
    expect(document.documentElement.lang).toBe('fr');
  });

  it('switches the whole document to right-to-left for Arabic and remembers the choice', () => {
    const service = TestBed.inject(LanguageService);
    service.init();
    service.use('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.lang).toBe('ar');
    expect(localStorage.getItem('dd-erp.lang')).toBe('ar');
    service.use('en');
    expect(document.documentElement.dir).toBe('ltr');
  });
});
