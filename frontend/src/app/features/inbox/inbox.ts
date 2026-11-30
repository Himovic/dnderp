import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { Notify } from '../../shared/notify';

interface InboxItem {
  taskId: string;
  documentType: string;
  documentId: string;
  label: string;
  amount: number | null;
  initiator: string;
  stepName: string;
  approverRole: string;
  createdAt: string;
  dueAt: string;
  escalated: boolean;
  ownDocument: boolean;
}

/** Unified "to validate" inbox (tasks of my roles and of roles delegated to me). */
@Component({
  selector: 'erp-inbox',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatCardModule, MatButtonModule, MatChipsModule, MatFormFieldModule, MatInputModule, FormsModule,
    TranslatePipe, DatePipe, DecimalPipe],
  template: `
    <h1>{{ 'inbox.title' | translate }}</h1>
    @if (items().length === 0) {
      <p data-testid="inbox-empty">{{ 'inbox.empty' | translate }}</p>
    }
    @for (item of items(); track item.taskId) {
      <mat-card appearance="outlined" class="task" data-testid="inbox-item">
        <mat-card-header>
          <mat-card-title>{{ item.label }}</mat-card-title>
          <mat-card-subtitle>
            {{ item.stepName }} · {{ 'role.' + item.approverRole | translate }} ·
            {{ 'inbox.submittedBy' | translate }} {{ item.initiator }}
          </mat-card-subtitle>
        </mat-card-header>
        <mat-card-content>
          @if (item.amount !== null) {
            <p class="amount">{{ item.amount | number: '1.2-2' }} DZD</p>
          }
          <p>{{ 'inbox.due' | translate }} {{ item.dueAt | date: 'short' }}
            @if (item.escalated) { <mat-chip class="late">{{ 'inbox.escalated' | translate }}</mat-chip> }
          </p>
          <mat-form-field appearance="outline" class="comment">
            <mat-label>{{ 'inbox.comment' | translate }}</mat-label>
            <input matInput [(ngModel)]="comments[item.taskId]" data-testid="inbox-comment" />
          </mat-form-field>
        </mat-card-content>
        <mat-card-actions>
          <button mat-flat-button (click)="approve(item)" data-testid="inbox-approve" [disabled]="item.ownDocument">
            {{ 'inbox.approve' | translate }}
          </button>
          <button mat-stroked-button (click)="reject(item)" data-testid="inbox-reject" [disabled]="item.ownDocument">
            {{ 'inbox.reject' | translate }}
          </button>
          @if (item.ownDocument) {
            <span class="own">{{ 'inbox.ownDocument' | translate }}</span>
          }
        </mat-card-actions>
      </mat-card>
    }
  `,
  styles: `
    .task { margin-bottom: 12px; }
    .amount { font-size: 18px; font-weight: 600; }
    .comment { width: 100%; }
    .late { margin-inline-start: 8px; }
    .own { opacity: 0.7; margin-inline-start: 12px; }
  `,
})
export class Inbox {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  protected readonly items = signal<InboxItem[]>([]);
  protected comments: Record<string, string> = {};

  constructor() {
    this.load();
  }

  load(): void {
    this.api.get<Page<InboxItem>>('platform/workflow/inbox', { size: 200 }).subscribe({
      next: (p) => this.items.set(p.content),
      error: (e) => this.notify.error(e),
    });
  }

  approve(item: InboxItem): void {
    this.api.post(`platform/workflow/tasks/${item.taskId}/approve`, { comment: this.comments[item.taskId] }).subscribe({
      next: () => {
        this.notify.ok('inbox.approved');
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }

  reject(item: InboxItem): void {
    this.api.post(`platform/workflow/tasks/${item.taskId}/reject`, { comment: this.comments[item.taskId] }).subscribe({
      next: () => {
        this.notify.ok('inbox.rejected');
        this.load();
      },
      error: (e) => this.notify.error(e),
    });
  }
}
