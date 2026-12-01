import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Lookup } from '../../shared/lookup';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { amount } from '../../shared/simple-table';
import { TabNav } from '../../shared/tab-nav';
import { Row, SAL_TABS } from './sales.routes';

interface LineDraft {
  item: string;
  qty: number | null;
  weight: number | null;
  discount: number | null;
  price: string;
}

/** New order: prices come from the price list (PCI 0), only a discount can be requested. */
@Component({
  selector: 'erp-order-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, FormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, TranslatePipe],
  template: `
    <erp-tab-nav base="sales" prefix="sal" [tabs]="tabs" />
    <erp-page-header [title]="'sal.newOrder' | translate" icon="add_shopping_cart" [subtitle]="'sal.newOrderHint' | translate" />
    <section class="erp-card form">
      <mat-form-field appearance="outline"><mat-label>{{ 'sal.customerCode' | translate }}</mat-label>
        <input matInput [(ngModel)]="customer" data-testid="so-customer" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'sal.customerRef' | translate }}</mat-label>
        <input matInput [(ngModel)]="reference" data-testid="so-reference" /></mat-form-field>
      <mat-form-field appearance="outline" class="small"><mat-label>{{ 'fin.costCenter' | translate }}</mat-label>
        <input matInput [(ngModel)]="costCenter" data-testid="so-cc" /></mat-form-field>
    </section>
    <table class="lines">
      <tr><th>{{ 'pur.item' | translate }}</th><th>{{ 'field.pieces' | translate }}</th><th>{{ 'field.realWeight' | translate }}</th>
        <th>{{ 'sal.discountPct' | translate }}</th><th>{{ 'sal.listPrice' | translate }}</th><th></th></tr>
      @for (l of lines(); track $index; let i = $index) {
        <tr>
          <td><input [(ngModel)]="l.item" (blur)="price(i)" [attr.data-testid]="'so-item-' + i" size="12" /></td>
          <td><input type="number" [(ngModel)]="l.qty" [attr.data-testid]="'so-qty-' + i" /></td>
          <td><input type="number" [(ngModel)]="l.weight" [attr.data-testid]="'so-weight-' + i" /></td>
          <td><input type="number" [(ngModel)]="l.discount" [attr.data-testid]="'so-discount-' + i" /></td>
          <td class="muted" [attr.data-testid]="'so-price-' + i">{{ l.price }}</td>
          <td><button mat-icon-button (click)="remove(i)"><mat-icon>delete</mat-icon></button></td>
        </tr>
      }
    </table>
    <div class="actions">
      <button mat-button (click)="add()" data-testid="so-add-line"><mat-icon>add</mat-icon>{{ 'fin.addLine' | translate }}</button>
      <button mat-flat-button (click)="save()" data-testid="so-save">{{ 'common.save' | translate }}</button>
    </div>
  `,
  styles: `.form { display: flex; gap: 12px; flex-wrap: wrap; padding: 12px 16px; margin-bottom: 12px; } .small { width: 140px; }
    .lines { width: 100%; } .lines td, .lines th { padding: 6px; } .lines input { width: 110px; }
    .muted { color: var(--mat-sys-on-surface-variant); } .actions { display: flex; gap: 12px; margin-top: 12px; }`,
})
export class OrderForm {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly lookup = inject(Lookup);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  private readonly company = inject(CompanyContext);
  protected readonly tabs = SAL_TABS;
  protected customer = '';
  protected reference = '';
  protected costCenter = '';
  protected readonly lines = signal<LineDraft[]>([{ item: '', qty: null, weight: null, discount: null, price: '' }]);

  add(): void {
    this.lines.update((l) => [...l, { item: '', qty: null, weight: null, discount: null, price: '' }]);
  }

  remove(i: number): void {
    this.lines.update((l) => l.filter((_, j) => j !== i));
  }

  async price(i: number): Promise<void> {
    const l = this.lines()[i];
    const customerId = await this.lookup.partner(this.customer);
    const itemId = await this.lookup.item(l.item);
    if (!customerId || !itemId) {
      return;
    }
    const p = await firstValueFrom(this.api.get<Row>(`sales/companies/${this.company.current()?.id}/price`,
      { customerId, itemId }));
    l.price = p['unitPrice'] === undefined ? '—'
      : `${amount(p['unitPrice'])} ${p['priceBasis'] === 'SECONDARY' ? '/ kg' : '/ u'} · ${this.translate.instant('sal.maxDiscount')} ${p['maxDiscount']} %`;
    this.lines.update((x) => [...x]);
  }

  async save(): Promise<void> {
    try {
      const customerId = await this.lookup.partner(this.customer);
      if (!customerId) {
        this.notify.error({ error: { detail: this.translate.instant('sal.unknownCustomer') } });
        return;
      }
      const lines = [];
      for (const l of this.lines().filter((x) => x.item && x.qty)) {
        const itemId = await this.lookup.item(l.item);
        if (!itemId) {
          this.notify.error({ error: { detail: this.translate.instant('inv.unknownItem') + ' ' + l.item } });
          return;
        }
        lines.push({ itemId, qtyPrimary: l.qty, qtySecondary: l.weight, unitPrice: null, discountPct: l.discount });
      }
      const o = await firstValueFrom(this.api.post<Row>(`sales/companies/${this.company.current()?.id}/orders`, {
        customerId, channel: 'DIRECT', customerReference: this.reference || null, requestedDate: null,
        deliveryAddress: null, costCenter: this.costCenter || null, lines,
      }));
      this.router.navigate(['/sales/orders', o['id']]);
    } catch (e) {
      this.notify.error(e);
    }
  }
}
