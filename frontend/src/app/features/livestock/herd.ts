import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { SimpleColumn, SimpleTable } from '../../shared/simple-table';
import { qty } from '../inventory/inventory.routes';
import { Row } from './livestock.routes';

/** Herd: purchase of tagged animals, ante-mortem inspection, slaughter into a carcass lot (yield), slaughter history. */
@Component({
  selector: 'erp-herd',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader, SimpleTable, FormsModule, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-page-header [title]="'liv.title' | translate" icon="agriculture" [subtitle]="'liv.hint' | translate" />
    <section class="erp-card row">
      <strong>{{ 'liv.purchase' | translate }}</strong>
      <input [(ngModel)]="supplier" [placeholder]="'liv.supplier' | translate" data-testid="liv-supplier" />
      <input [(ngModel)]="certificate" [placeholder]="'liv.certificate' | translate" data-testid="liv-certificate" />
      <input type="number" [(ngModel)]="price" [placeholder]="'liv.pricePerKg' | translate" data-testid="liv-price" />
      <input [(ngModel)]="tags" [placeholder]="'liv.tags' | translate" data-testid="liv-tags" class="wide" />
      <button mat-flat-button (click)="purchase()" data-testid="liv-purchase">{{ 'common.save' | translate }}</button>
    </section>
    <table class="lines" data-testid="liv-animals">
      <tr><th></th><th>{{ 'liv.tag' | translate }}</th><th>{{ 'liv.species' | translate }}</th><th>{{ 'liv.weight' | translate }}</th>
        <th>{{ 'liv.inspection' | translate }}</th><th>{{ 'field.status' | translate }}</th><th>{{ 'liv.carcassWeight' | translate }}</th><th></th></tr>
      @for (a of animals(); track a['id']; let i = $index) {
        <tr data-testid="liv-animal">
          <td><input type="checkbox" [(ngModel)]="picked[i]" [attr.data-testid]="'liv-pick-' + i" /></td>
          <td>{{ a['tag'] }}</td><td>{{ a['species'] }}</td><td class="num">{{ fmt(a['last_weight']) }}</td>
          <td>{{ a['last_inspection'] ?? '—' }}</td><td>{{ 'liv.status.' + a['status'] | translate }}</td>
          <td><input type="number" [(ngModel)]="carcass[i]" [attr.data-testid]="'liv-carcass-' + i" /></td>
          <td>@if (a['status'] === 'IN_PEN') {
            <button mat-button (click)="inspect(a, 'FIT')" [attr.data-testid]="'liv-fit-' + i">{{ 'liv.fit' | translate }}</button>
            <button mat-button (click)="inspect(a, 'UNFIT')">{{ 'liv.unfit' | translate }}</button> }</td>
        </tr>
      }
    </table>
    <div class="row">
      <input [(ngModel)]="carcassItem" [placeholder]="'liv.carcassItem' | translate" data-testid="liv-carcass-item" />
      <button mat-flat-button (click)="slaughter()" data-testid="liv-slaughter"><mat-icon>content_cut</mat-icon>{{ 'liv.slaughter' | translate }}</button>
    </div>
    <h2>{{ 'liv.slaughters' | translate }}</h2>
    <erp-simple-table [columns]="slaughterColumns" [rows]="slaughters()" testId="liv-slaughters" />
  `,
  styles: `.row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; padding: 12px 16px; margin: 8px 0; }
    .row input { padding: 8px; border-radius: 8px; border: 1px solid var(--mat-sys-outline-variant); background: transparent; color: inherit; }
    .wide { flex: 1; min-width: 260px; } .lines { width: 100%; } .lines td, .lines th { padding: 6px 8px; }
    .lines input[type=number] { width: 90px; } .num { text-align: end; }`,
})
export class Herd {
  private readonly api = inject(ApiClient);
  private readonly lookup = inject(Lookup);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  private readonly company = inject(CompanyContext);
  protected readonly fmt = qty;
  protected readonly animals = signal<Row[]>([]);
  protected readonly slaughters = signal<Row[]>([]);
  protected picked: boolean[] = [];
  protected carcass: (number | null)[] = [];
  protected supplier = '';
  protected certificate = '';
  protected price: number | null = null;
  protected tags = '';
  protected carcassItem = 'CARC-BOV';
  protected readonly slaughterColumns: SimpleColumn<Row>[] = [
    { key: 'number', label: 'fin.number', value: (s) => s['number'] },
    { key: 'heads', label: 'liv.heads', value: (s) => s['head_count'] },
    { key: 'live', label: 'liv.liveWeight', value: (s) => qty(s['live_weight']) },
    { key: 'carcass', label: 'liv.carcassWeight', value: (s) => qty(s['carcass_weight']) },
    { key: 'yield', label: 'prd.yield', value: (s) => `${qty(s['yield_pct'])} %` },
    { key: 'lot', label: 'pur.lot', value: (s) => s['lot_number'] },
  ];

  constructor() {
    effect(() => {
      if (this.company.current()) {
        untracked(() => this.load());
      }
    });
  }

  private load(): void {
    const id = this.company.current()?.id;
    this.api.get<Page<Row>>(`livestock/companies/${id}/animals`, { status: 'IN_PEN', size: 200 }).subscribe({
      next: (p) => {
        this.animals.set(p.content);
        this.picked = p.content.map(() => false);
        this.carcass = p.content.map(() => null);
      },
      error: () => undefined,
    });
    this.api.get<Row[]>(`livestock/companies/${id}/slaughters`).subscribe({ next: (s) => this.slaughters.set(s),
      error: () => undefined });
  }

  /** Tags as "TAG:weight" separated by commas. */
  async purchase(): Promise<void> {
    try {
      const supplierId = await this.lookup.partner(this.supplier);
      const animals = this.tags.split(',').map((t) => t.trim()).filter((t) => t).map((t) => {
        const [tag, weight] = t.split(':');
        return { tag, species: 'BOVINE', sex: 'M', breed: null, weight: Number(weight) };
      });
      await firstValueFrom(this.api.post(`livestock/companies/${this.company.current()?.id}/purchases`, { supplierId,
        date: null, pricePerKg: this.price, healthCertificate: this.certificate, origin: null, penId: null, animals }));
      this.tags = '';
      this.load();
    } catch (e) {
      this.notify.error(e);
    }
  }

  inspect(a: Row, result: string): void {
    this.api.post(`livestock/animals/${a['id']}/inspections`, { result, notes: null, withdrawalDays: null }).subscribe({
      next: () => this.load(), error: (e) => this.notify.error(e) });
  }

  async slaughter(): Promise<void> {
    const itemId = await this.lookup.item(this.carcassItem);
    if (!itemId) {
      this.notify.error({ error: { detail: this.translate.instant('inv.unknownItem') } });
      return;
    }
    const lines = this.animals().map((a, i) => ({ animalId: a['id'], carcassWeight: this.carcass[i], picked: this.picked[i] }))
      .filter((l) => l.picked).map((l) => ({ animalId: l.animalId, carcassWeight: l.carcassWeight }));
    this.api.post(`livestock/companies/${this.company.current()?.id}/slaughters`, { carcassItemId: itemId, lines }).subscribe({
      next: () => this.load(), error: (e) => this.notify.error(e) });
  }
}
