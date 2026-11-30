import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { AppConfigService } from '../config/app-config';
import { LanguageService } from '../i18n/language.service';
import { AuthService } from './auth.service';

/** Adds the bearer token and the UI language to calls aimed at the ERP API only. */
export const apiInterceptor: HttpInterceptorFn = (req, next) => {
  const apiUrl = inject(AppConfigService).value.apiUrl;
  if (!req.url.startsWith(apiUrl)) {
    return next(req);
  }
  const token = inject(AuthService).accessToken();
  const lang = inject(LanguageService).current();
  const headers: Record<string, string> = { 'Accept-Language': lang };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  return next(req.clone({ setHeaders: headers }));
};
