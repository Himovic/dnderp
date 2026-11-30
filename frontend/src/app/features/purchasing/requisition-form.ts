import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { TabNav } from '../../shared/tab-nav';
import { PUR_TABS, Row } from './purchasing.routes';

interface LineDraft {
  item: string;
  specifications: string;
  qty: number | null;
  qty2: number | null;
  price: number | null;
}

/** Purchase requisition (PCI 0: cost centre, justification and specifications are mandatory). */
@Component({
  selector: 'erp-requisition-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="purchasing" prefix="pur" [tabs]="tabs" />
    <h1>{{ 'pur.newRequisition' | translate }}</h1>
    <div class="row">
      <mat-form-field appearance="outline"><mat-label>{{ 'fin.costCenter' | translate }}</mat-label>
        <input matInput [(ngModel)]="costCenter" data-testid="req-cc" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'pur.neededBy' | translate }}</mat-label>
        <input matInput type="date" [(ngModel)]="neededBy" /></mat-form-field>
      <mat-form-field appearance="outline" class="grow"><mat-label>{{ 'fin.description' | translate }}</mat-label>
        <input matInput [(ngModel)]="description" data-testid="req-description" /></mat-form-field>
    </div>
    <mat-form-field appearance="outline" class="full"><mat-label>{{ 'pur.justification' | translate }}</mat-label>
      <textarea matInput rows="2" [(ngModel)]="justification" data-testid="req-justification"></textarea></mat-form-field>
    <table class="lines">
      <thead><tr><th>{{ 'pur.item' | translate }}</th><th>{{ 'pur.specifications' | translate }}</th>
        <th>{{ 'field.pieces' | translate }}</th><th>{{ 'field.realWeight' | translate }}</th>
        <th>{{ 'pur.estimatedPrice' | translate }}</th><th></th></tr></thead>
      <tbody>
        @for (l of lines(); track $index; let i = $index) {
          <tr>
            <td><input [(ngModel)]="l.item" [attr.data-testid]="'req-item-' + i" size="12" /></td>
            <td><input [(ngModel)]="l.specifications" [attr.data-testid]="'req-specs-' + i" size="24" /></td>
            <td><input type="number" [(ngModel)]="l.qty" [attr.data-testid]="'req-qty-' + i" /></td>
            <td><input type="number" [(ngModel)]="l.qty2" [attr.data-testid]="'req-qty2-' + i" /></td>
            <td><input type="number" [(ngModel)]="l.price" [attr.data-testid]="'req-price-' + i" /></td>
            <td><button mat-icon-button (click)="remove(i)"><mat-icon>delete</mat-icon></button></td>
          </tr>
        }
      </tbody>
    </table>
    <button mat-button (click)="add()">{{ 'fin.addLine' | translate }}</button>
    <button mat-flat-button (click)="save()" [disabled]="saving()" data-testid="req-save">{{ 'common.save' | translate }}</button>
  `,
  styles: `.row { display: flex; gap: 8px; flex-wrap: wrap; } .grow { flex: 1; } .full { width: 100%; }
    .lines { width: 100%; margin-bottom: 12px; } .lines input { width: 100%; }`,
})
export class RequisitionForm {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly lookup = inject(Lookup);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = PUR_TABS;
  protected readonly lines = signal<LineDraft[]>([this.blank()]);
  protected readonly saving = signal(false);
  protected costCenter = '';
  protected neededBy = '';
  protected description = '';
  protected justification = '';

  private blank(): LineDraft {
    return { item: '', specifications: '', qty: null, qty2: null, price: null };
  }

  add(): void {
    this.lines.update((l) => [...l, this.blank()]);
  }

  remove(i: number): void {
    this.lines.update((l) => l.filter((_, k) => k !== i));
  }

  async save(): Promise<void> {
    this.saving.set(true);
    try {
      const lines = [];
      for (const l of this.lines().filter((x) => x.item)) {
        const itemId = await this.lookup.item(l.item);
        if (!itemId) {
          throw { error: { detail: `${l.item} ?` } };
        }
        lines.push({ itemId, description: null, specifications: l.specifications, qtyPrimary: l.qty,
          qtySecondary: l.qty2, estimatedPrice: l.price });
      }
      const r = await firstValueFrom(this.api.post<Row>(`purchasing/companies/${this.company.current()?.id}/requisitions`, {
        costCenter: this.costCenter, neededBy: this.neededBy || null, description: this.description,
        justification: this.justification, lines,
      }));
      this.router.navigate(['/purchasing/requisitions', r['id']]);
    } catch (e) {
      this.notify.error(e);
    } finally {
      this.saving.set(false);
    }
  }
}
