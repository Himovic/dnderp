import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';

interface Ticket {
  number: string;
  title: string;
  priority: string;
  status: string;
  requester: string;
  slaDueAt: string;
  escalated: boolean;
}

@Component({
  selector: 'erp-helpdesk',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DataTable, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, FormsModule,
    TranslatePipe],
  template: `
    <h1>{{ 'domain.helpdesk' | translate }}</h1>
    <mat-card appearance="outlined"><mat-card-content>
      <mat-form-field appearance="outline"><mat-label>{{ 'field.title' | translate }}</mat-label>
        <input matInput [(ngModel)]="title" data-testid="ticket-title" /></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>{{ 'field.priority' | translate }}</mat-label>
        <mat-select [(ngModel)]="priority" data-testid="ticket-priority">
          @for (p of ['P1', 'P2', 'P3', 'P4']; track p) { <mat-option [value]="p">{{ p }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field appearance="outline" class="wide"><mat-label>{{ 'field.description' | translate }}</mat-label>
        <textarea matInput [(ngModel)]="description" data-testid="ticket-description"></textarea></mat-form-field>
      <button mat-flat-button (click)="open()" data-testid="ticket-open">{{ 'helpdesk.open' | translate }}</button>
    </mat-card-content></mat-card>
    <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="reload()" testId="tickets-table" />
  `,
  styles: `.wide { width: 100%; } mat-card { margin-bottom: 16px; }`,
})
export class Helpdesk {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected title = '';
  protected description = '';
  protected priority = 'P3';
  protected readonly reload = signal(0);
  protected readonly columns: Column<Ticket>[] = [
    { key: 'number', label: 'field.number', value: (t) => t.number },
    { key: 'title', label: 'field.title', value: (t) => t.title },
    { key: 'priority', label: 'field.priority', value: (t) => t.priority },
    { key: 'status', label: 'field.status', value: (t) => t.status },
    { key: 'sla', label: 'SLA', value: (t) => t.slaDueAt.substring(0, 16).replace('T', ' ') + (t.escalated ? ' ⚠' : '') },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Ticket>>('platform/helpdesk/tickets', { page: r.page, size: r.size });

  open(): void {
    this.api.post('platform/helpdesk/tickets', { title: this.title, description: this.description, priority: this.priority })
      .subscribe({
        next: () => {
          this.notify.ok('helpdesk.opened');
          this.title = '';
          this.description = '';
          this.reload.update((v) => v + 1);
        },
        error: (e) => this.notify.error(e),
      });
  }
}
