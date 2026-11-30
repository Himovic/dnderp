import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient, Page } from '../core/api/api-client';
import { CompanyContext } from '../core/context/company-context';

/** Resolves business codes typed by users (item, partner) to identifiers through the master data API. */
@Injectable({ providedIn: 'root' })
export class Lookup {
  private readonly api = inject(ApiClient);
  private readonly company = inject(CompanyContext);

  async item(code: string): Promise<string | null> {
    return this.find('masterdata/items', code);
  }

  async partner(code: string): Promise<string | null> {
    return this.find('masterdata/partners', code);
  }

  private async find(path: string, code: string): Promise<string | null> {
    const c = code?.trim();
    if (!c) {
      return null;
    }
    const page = await firstValueFrom(this.api.get<Page<{ id: string; code: string }>>(path,
      { companyId: this.company.current()?.id, q: c, size: 50 }));
    return page.content.find((x) => x.code === c)?.id ?? null;
  }
}
