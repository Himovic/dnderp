import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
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
  legalName: string;
  legalForm: string;
  roles: string[];
  rc: string | null;
  nif: string | null;
  nis: string | null;
  ai: string | null;
  currency: string;
  paymentTermsDays: number;
  creditLimit: number | null;
  priceGroup: string | null;
  salesRep: string | null;
}

interface PartnerDto {
  id: string;
  code: string;
  status: string;
  attributes: Attributes;
  similarNames: string[];
}

interface BankAccount {
  id: string;
  rib: string;
  bankName: string;
  status: string;
  enteredBy: string;
  callbackBy: string | null;
}

/** Partner form with legal identifiers, validation and RIB under call-back verification. */
@Component({
  selector: 'erp-partner-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusChip, MdNav, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, FormsModule,
    TranslatePipe],
  template: `
    <erp-md-nav />
    <h1 data-testid="partner-title">{{ partner()?.code ?? ('md.newPartner' | translate) }}
      @if (partner(); as p) { — <erp-status data-testid="partner-status" [status]="p.status" [label]="'status.' + p.status | translate" /> }</h1>
    <mat-card appearance="outlined"><mat-card-content>
      <div class="grid">
        <mat-form-field appearance="outline"><mat-label>{{ 'field.code' | translate }}</mat-label>
          <input matInput [(ngModel)]="code" [disabled]="!!id" data-testid="partner-code" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'field.legalName' | translate }}</mat-label>
          <input matInput [(ngModel)]="a.legalName" data-testid="partner-name" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'field.legalForm' | translate }}</mat-label>
          <mat-select [(ngModel)]="a.legalForm">
            @for (f of forms; track f) { <mat-option [value]="f">{{ f }}</mat-option> }</mat-select></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'field.roles' | translate }}</mat-label>
          <mat-select [(ngModel)]="a.roles" multiple data-testid="partner-roles">
            @for (r of roleList; track r) { <mat-option [value]="r">{{ 'partnerRole.' + r | translate }}</mat-option> }
          </mat-select></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>RC</mat-label>
          <input matInput [(ngModel)]="a.rc" data-testid="partner-rc" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>NIF</mat-label>
          <input matInput [(ngModel)]="a.nif" data-testid="partner-nif" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>NIS</mat-label>
          <input matInput [(ngModel)]="a.nis" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'field.paymentTerms' | translate }}</mat-label>
          <input matInput type="number" [(ngModel)]="a.paymentTermsDays" /></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>{{ 'field.creditLimit' | translate }}</mat-label>
          <input matInput type="number" [(ngModel)]="a.creditLimit" /></mat-form-field>
      </div>
      @for (s of partner()?.similarNames ?? []; track s) { <p class="warn">⚠ {{ 'md.possibleDuplicate' | translate }} : {{ s }}</p> }
      <button mat-flat-button (click)="save()" data-testid="partner-save">{{ 'common.save' | translate }}</button>
      @if (partner()?.status === 'DRAFT') {
        <button mat-stroked-button (click)="validate()" data-testid="partner-validate">{{ 'md.validate' | translate }}</button>
      }
    </mat-card-content></mat-card>
    @if (id) {
      <mat-card appearance="outlined"><mat-card-header><mat-card-title>RIB</mat-card-title></mat-card-header>
        <mat-card-content>
          @for (b of accounts(); track b.id) {
            <p data-testid="bank-account">{{ b.bankName }} · {{ b.rib }} · {{ 'status.' + b.status | translate }}
              ({{ b.enteredBy }}{{ b.callbackBy ? ' / ' + b.callbackBy : '' }})
              @if (b.status === 'PENDING_CALLBACK') {
                <button mat-button (click)="callback(b)" data-testid="bank-callback">{{ 'md.callback' | translate }}</button>
              }
            </p>
          }
          <mat-form-field appearance="outline"><mat-label>{{ 'field.bank' | translate }}</mat-label>
            <input matInput [(ngModel)]="bankName" /></mat-form-field>
          <mat-form-field appearance="outline"><mat-label>RIB (20)</mat-label>
            <input matInput [(ngModel)]="rib" data-testid="bank-rib" /></mat-form-field>
          <button mat-stroked-button (click)="addRib()" data-testid="bank-add">{{ 'common.add' | translate }}</button>
        </mat-card-content></mat-card>
    }
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 0 16px; }
           mat-card { margin-bottom: 16px; } .warn { color: #b26a00; }`,
})
export class PartnerForm {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  protected readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id');
  protected readonly partner = signal<PartnerDto | null>(null);
  protected readonly accounts = signal<BankAccount[]>([]);
  protected readonly forms = ['SARL', 'SPA', 'EURL', 'SNC', 'EPE', 'PERSON'];
  protected readonly roleList = ['CUSTOMER', 'SUPPLIER', 'BREEDER', 'CARRIER', 'PROVIDER', 'EMPLOYEE', 'PROSPECT'];
  protected code = '';
  protected bankName = '';
  protected rib = '';
  protected a: Attributes = { legalName: '', legalForm: 'SARL', roles: ['CUSTOMER'], rc: null, nif: null, nis: null,
    ai: null, currency: 'DZD', paymentTermsDays: 30, creditLimit: null, priceGroup: null, salesRep: null };

  constructor() {
    if (this.id) {
      this.api.get<PartnerDto>(`masterdata/partners/${this.id}`).subscribe({
        next: (p) => {
          this.partner.set(p);
          this.code = p.code;
          this.a = { ...p.attributes, roles: [...p.attributes.roles] };
        },
        error: (e) => this.notify.error(e),
      });
      this.loadAccounts();
    }
  }

  private loadAccounts(): void {
    this.api.get<BankAccount[]>(`masterdata/partners/${this.id}/bank-accounts`)
      .subscribe({ next: (a) => this.accounts.set(a), error: () => undefined });
  }

  save(): void {
    const body = { companyId: this.company.current()?.id, code: this.code, attributes: this.a };
    const call = this.id ? this.api.put<PartnerDto>(`masterdata/partners/${this.id}`, body)
      : this.api.post<PartnerDto>('masterdata/partners', body);
    call.subscribe({
      next: (p) => {
        this.partner.set(p);
        this.notify.ok('common.saved');
        if (!this.id) {
          this.router.navigate(['/masterdata/partners', p.id]);
        }
      },
      error: (e) => this.notify.error(e),
    });
  }

  validate(): void {
    this.api.post<PartnerDto>(`masterdata/partners/${this.id}/validate`).subscribe({
      next: (p) => this.partner.set({ ...p, similarNames: [] }),
      error: (e) => this.notify.error(e),
    });
  }

  addRib(): void {
    this.api.post(`masterdata/partners/${this.id}/bank-accounts`, { bankName: this.bankName, rib: this.rib, currency: 'DZD' })
      .subscribe({ next: () => this.loadAccounts(), error: (e) => this.notify.error(e) });
  }

  callback(b: BankAccount): void {
    const note = prompt('Contre-appel : personne et numéro appelés');
    if (note) {
      this.api.post(`masterdata/partners/bank-accounts/${b.id}/callback`, { confirmed: true, note })
        .subscribe({ next: () => this.loadAccounts(), error: (e) => this.notify.error(e) });
    }
  }
}
