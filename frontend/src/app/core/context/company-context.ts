import { Injectable, computed, inject, signal } from '@angular/core';
import { ApiClient } from '../api/api-client';

export interface Company {
  id: string;
  code: string;
  name: string;
  currency: string;
}

const KEY = 'dd-erp.company';

/** Company the user is working on (unlimited companies; choice persisted per browser). */
@Injectable({ providedIn: 'root' })
export class CompanyContext {
  private readonly api = inject(ApiClient);
  readonly companies = signal<Company[]>([]);
  readonly selectedId = signal<string | null>(readStored());
  readonly current = computed(
    () => this.companies().find((c) => c.id === this.selectedId()) ?? this.companies()[0] ?? null,
  );

  load(): void {
    this.api.get<Company[]>('platform/companies').subscribe({
      next: (list) => this.companies.set(list),
      error: () => this.companies.set([]),
    });
  }

  select(id: string): void {
    this.selectedId.set(id);
    try {
      localStorage.setItem(KEY, id);
    } catch {
      // storage unavailable
    }
  }
}

function readStored(): string | null {
  try {
    return localStorage.getItem(KEY);
  } catch {
    return null;
  }
}
