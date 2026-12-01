import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { MdNav } from './md-nav';

interface PartnerRow {
  id: string;
  code: string;
  status: string;
  attributes: { legalName: string; roles: string[]; nif: string | null; rc: string | null };
}

@Component({
  selector: 'erp-partners',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MdNav, DataTable, MatFormFieldModule, MatInputModule, MatButtonModule, FormsModule, RouterLink, TranslatePipe],
  template: `
    <erp-md-nav />
    <div class="head">
      <h1>{{ 'md.partners' | translate }}</h1>
      <a mat-flat-button routerLink="/masterdata/partners/new" data-testid="partner-new">{{ 'common.new' | translate }}</a>
    </div>
    <mat-form-field appearance="outline"><mat-label>{{ 'common.search' | translate }}</mat-label>
      <input matInput [ngModel]="q()" (ngModelChange)="q.set($event)" data-testid="partners-search" /></mat-form-field>
    @if (company.current()) {
      <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="partners-table"
                      (rowClick)="open($event)" />
    }
  `,
  styles: `.head { display: flex; align-items: center; justify-content: space-between; }`,
})
export class Partners {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly q = signal('');
  protected readonly key = computed(() => `${this.q()}|${this.company.current()?.id}`);
  protected readonly columns: Column<PartnerRow>[] = [
    { key: 'code', label: 'field.code', value: (p) => p.code },
    { key: 'legalName', label: 'field.legalName', value: (p) => p.attributes.legalName },
    { key: 'roles', label: 'field.roles', value: (p) => p.attributes.roles.join(', ') },
    { key: 'nif', label: 'NIF', value: (p) => p.attributes.nif ?? '—' },
    { key: 'status', label: 'field.status', value: (p) => this.translate.instant('status.' + p.status),
      status: (p) => String(p.status) },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<PartnerRow>>('masterdata/partners', {
      companyId: this.company.current()?.id, q: this.q(), page: r.page, size: r.size,
    });

  open(p: PartnerRow): void {
    this.router.navigate(['/masterdata/partners', p.id]);
  }
}
