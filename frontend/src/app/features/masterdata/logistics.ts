import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { MatExpansionModule } from '@angular/material/expansion';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { MdNav } from './md-nav';

interface Warehouse { id: string; code: string; name: string; kind: string }
interface Zone { id: string; code: string; name: string; kind: string; temperatureClass: string; coldRoomNumber: number | null }
interface Location { code: string; zoneId: string; capacityPallets: number | null; blocked: boolean }

/** Warehouses → zones (cold rooms, quarantine, NC isolation…) → addressed locations. */
@Component({
  selector: 'erp-logistics',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MdNav, MatExpansionModule, TranslatePipe],
  template: `
    <erp-md-nav />
    <h1>{{ 'md.logistics' | translate }}</h1>
    <mat-accordion>
      @for (w of warehouses(); track w.id) {
        <mat-expansion-panel (opened)="open(w)" data-testid="warehouse">
          <mat-expansion-panel-header>{{ w.code }} — {{ w.name }} ({{ w.kind }})</mat-expansion-panel-header>
          @for (z of zones()[w.id] ?? []; track z.id) {
            <p><strong>{{ z.code }}</strong> {{ z.name }} · {{ z.kind }} · {{ z.temperatureClass }}
              — {{ countIn(w.id, z.id) }} {{ 'md.locations' | translate }}</p>
          }
        </mat-expansion-panel>
      }
    </mat-accordion>
  `,
})
export class Logistics {
  private readonly api = inject(ApiClient);
  private readonly company = inject(CompanyContext);
  protected readonly warehouses = signal<Warehouse[]>([]);
  protected readonly zones = signal<Record<string, Zone[]>>({});
  protected readonly locations = signal<Record<string, Location[]>>({});

  constructor() {
    effect(() => {
      const c = this.company.current();
      if (c) {
        this.api.get<Warehouse[]>('masterdata/warehouses', { companyId: c.id })
          .subscribe({ next: (w) => this.warehouses.set(w), error: () => undefined });
      }
    });
  }

  open(w: Warehouse): void {
    this.api.get<Zone[]>(`masterdata/warehouses/${w.id}/zones`).subscribe((z) => this.zones.update((m) => ({ ...m, [w.id]: z })));
    this.api.get<Page<Location>>(`masterdata/warehouses/${w.id}/locations`, { size: 500 })
      .subscribe((l) => this.locations.update((m) => ({ ...m, [w.id]: l.content })));
  }

  countIn(warehouseId: string, zoneId: string): number {
    return (this.locations()[warehouseId] ?? []).filter((l) => l.zoneId === zoneId).length;
  }
}
