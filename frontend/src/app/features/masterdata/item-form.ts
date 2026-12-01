import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, Router } from '@angular/router';
import { StatusChip } from '../../shared/status-chip';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { MdNav } from './md-nav';

interface Attributes {
  nameFr: string;
  nameAr: string | null;
  familyId: string | null;
  itemType: string;
  stockUom: string;
  salesUom: string | null;
  weightUom: string;
  catchWeight: boolean;
  nominalWeight: number | null;
  weightTolerancePct: number | null;
  storageCondition: string;
  tempMin: number | null;
  tempMax: number | null;
  shelfLifeDays: number | null;
  shelfLifeType: string | null;
  lotManaged: boolean;
  pickingPolicy: string;
  vatCode: string | null;
  accountCategory: string | null;
}

interface ItemDto {
  id: string;
  code: string;
  attributes: Attributes;
  status: string;
  createdBy: string;
  validatedBy: string | null;
  gtins: string[];
}

/** Item form: creation, submission, data-owner validation, dual-quantity check. */
@Component({
  selector: 'erp-item-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusChip, MdNav, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatCheckboxModule,
    MatButtonModule, FormsModule, TranslatePipe],
  templateUrl: './item-form.html',
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 0 16px; }
           .actions { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px; }
           .similar { color: #b26a00; }`,
})
export class ItemForm {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id');
  protected readonly item = signal<ItemDto | null>(null);
  protected readonly similar = signal<string[]>([]);
  protected readonly dualResult = signal<string | null>(null);
  protected readonly types = ['RAW_MATERIAL', 'CARCASS', 'CUT', 'FINISHED', 'BY_PRODUCT', 'PACKAGING', 'SPARE_PART',
    'SERVICE', 'LIVESTOCK', 'CONSUMABLE'];
  protected readonly storages = ['FRESH', 'FROZEN', 'DRY', 'AMBIENT'];
  protected readonly uoms = ['PCE', 'COL', 'CRT', 'PAL', 'TET', 'KG', 'L'];
  protected code = '';
  protected gtin = '';
  protected dualPrimary: number | null = null;
  protected dualSecondary: number | null = null;
  protected a: Attributes = {
    nameFr: '', nameAr: null, familyId: null, itemType: 'CUT', stockUom: 'COL', salesUom: null, weightUom: 'KG',
    catchWeight: true, nominalWeight: null, weightTolerancePct: null, storageCondition: 'FRESH', tempMin: 0, tempMax: 4,
    shelfLifeDays: null, shelfLifeType: 'DLC', lotManaged: true, pickingPolicy: 'FEFO', vatCode: null,
    accountCategory: null,
  };

  constructor() {
    if (this.id) {
      this.reload();
    }
  }

  private reload(): void {
    this.api.get<ItemDto>(`masterdata/items/${this.id}`).subscribe({
      next: (i) => {
        this.item.set(i);
        this.code = i.code;
        this.a = { ...i.attributes };
      },
      error: (e) => this.notify.error(e),
    });
  }

  checkSimilar(): void {
    const company = this.company.current()?.id;
    if (company && this.a.nameFr.length > 3) {
      this.api.get<ItemDto[]>('masterdata/items/similar', { companyId: company, name: this.a.nameFr, exclude: this.id })
        .subscribe({ next: (l) => this.similar.set(l.map((i) => `${i.code} — ${i.attributes.nameFr}`)), error: () => undefined });
    }
  }

  save(): void {
    const body = { companyId: this.company.current()?.id, code: this.code, attributes: this.a,
      gtins: this.gtin ? [this.gtin] : [] };
    const call = this.id ? this.api.put<ItemDto>(`masterdata/items/${this.id}`, body)
      : this.api.post<ItemDto>('masterdata/items', body);
    call.subscribe({
      next: (i) => {
        this.notify.ok('common.saved');
        if (!this.id) {
          this.router.navigate(['/masterdata/items', i.id]);
        } else {
          this.item.set(i);
        }
      },
      error: (e) => this.notify.error(e),
    });
  }

  action(name: 'submit' | 'validate'): void {
    this.api.post<ItemDto>(`masterdata/items/${this.id}/${name}`).subscribe({
      next: (i) => {
        this.item.set(i);
        this.notify.ok('common.saved');
      },
      error: (e) => this.notify.error(e),
    });
  }

  checkDual(): void {
    this.api.post<{ primary: number; secondary: number }>(`masterdata/items/${this.id}/dual-quantity-check`,
      { primary: this.dualPrimary, secondary: this.dualSecondary }).subscribe({
      next: (r) => this.dualResult.set(`✓ ${r.primary} / ${r.secondary} kg`),
      error: (e) => {
        this.dualResult.set(null);
        this.notify.error(e);
      },
    });
  }
}
