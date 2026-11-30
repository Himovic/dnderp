import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AppConfigService } from '../config/app-config';

export interface CurrentUser {
  subject: string;
  username: string;
  displayName: string;
  email: string | null;
  roles: string[];
  locale: string;
}

@Injectable({ providedIn: 'root' })
export class PlatformApi {
  private readonly http = inject(HttpClient);
  private readonly config = inject(AppConfigService);

  me(): Observable<CurrentUser> {
    return this.http.get<CurrentUser>(`${this.config.value.apiUrl}/api/v1/platform/me`);
  }
}
