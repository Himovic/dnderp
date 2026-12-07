import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AppConfigService } from '../config/app-config';

/** Server-side page (every list is paginated by the API). */
export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type QueryParams = Record<string, string | number | boolean | null | undefined>;

/** Thin typed wrapper over HttpClient rooted at the configured API URL. */
@Injectable({ providedIn: 'root' })
export class ApiClient {
  private readonly http = inject(HttpClient);
  private readonly config = inject(AppConfigService);

  url(path: string): string {
    return `${this.config.value.apiUrl}/api/v1/${path}`;
  }

  get<T>(path: string, query: QueryParams = {}): Observable<T> {
    return this.http.get<T>(this.url(path), { params: toParams(query) });
  }

  post<T>(path: string, body: unknown = {}, query: QueryParams = {}): Observable<T> {
    return this.http.post<T>(this.url(path), body, { params: toParams(query) });
  }

  put<T>(path: string, body: unknown): Observable<T> {
    return this.http.put<T>(this.url(path), body);
  }

  delete<T>(path: string, query: QueryParams = {}): Observable<T> {
    return this.http.delete<T>(this.url(path), { params: toParams(query) });
  }

  upload<T>(path: string, file: File, query: QueryParams = {}): Observable<T> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<T>(this.url(path), form, { params: toParams(query) });
  }

  postForm<T>(path: string, form: FormData): Observable<T> {
    return this.http.post<T>(this.url(path), form);
  }

  /** POST returning a file (controlled exports). */
  postBlob(path: string, body: unknown = {}): Observable<Blob> {
    return this.http.post(this.url(path), body, { responseType: 'blob' });
  }

  blob(path: string, query: QueryParams = {}): Observable<Blob> {
    return this.http.get(this.url(path), { params: toParams(query), responseType: 'blob' });
  }
}

export function toParams(query: QueryParams): HttpParams {
  let params = new HttpParams();
  for (const [k, v] of Object.entries(query)) {
    if (v !== null && v !== undefined && v !== '') {
      params = params.set(k, String(v));
    }
  }
  return params;
}

/** Extracts the translated business message of an RFC 9457 problem response. */
export function problemMessage(error: unknown): string {
  const e = error as { error?: { detail?: string; code?: string }; message?: string };
  return e?.error?.detail ?? e?.error?.code ?? e?.message ?? 'Erreur';
}
