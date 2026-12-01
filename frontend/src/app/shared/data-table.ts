import {
  ChangeDetectionStrategy,
  Component,
  effect,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSortModule, Sort } from '@angular/material/sort';
import { MatTableModule } from '@angular/material/table';
import { TranslatePipe } from '@ngx-translate/core';
import { Observable, Subscription } from 'rxjs';
import { Page } from '../core/api/api-client';
import { StatusChip } from './status-chip';

/** Column of a {@link DataTable}: a label key and a value accessor. */
export interface Column<T> {
  key: string;
  label: string;
  value: (row: T) => string | number | null | undefined;
  sortable?: boolean;
  /** Technical status of the row: the value is then rendered as a coloured status chip. */
  status?: (row: T) => string;
}

/** Request emitted by the table: server-side page, size and sort. */
export interface PageRequest {
  page: number;
  size: number;
  sort?: string;
}

/**
 * Server-side paginated table. The data volume is never limited: only one page is loaded at a time.
 */
@Component({
  selector: 'erp-data-table',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatTableModule, MatPaginatorModule, MatSortModule, MatProgressBarModule, TranslatePipe, StatusChip],
  template: `
    @if (loading()) {
      <mat-progress-bar mode="indeterminate" />
    }
    <table mat-table [dataSource]="rows()" matSort (matSortChange)="onSort($event)" class="table"
           [attr.data-testid]="testId()">
      @for (col of columns(); track col.key) {
        <ng-container [matColumnDef]="col.key">
          <th mat-header-cell *matHeaderCellDef mat-sort-header [disabled]="!col.sortable">
            {{ col.label | translate }}
          </th>
          <td mat-cell *matCellDef="let row">
            @if (col.status) { <erp-status [status]="col.status(row)" [label]="'' + (col.value(row) ?? '')" /> }
            @else { {{ col.value(row) }} }
          </td>
        </ng-container>
      }
      <tr mat-header-row *matHeaderRowDef="columnKeys()"></tr>
      <tr mat-row *matRowDef="let row; columns: columnKeys()" (click)="rowClick.emit(row)" class="row"
          data-testid="table-row"></tr>
    </table>
    @if (!loading() && rows().length === 0) {
      <p class="empty">{{ 'common.noData' | translate }}</p>
    }
    <mat-paginator [length]="total()" [pageSize]="size()" [pageSizeOptions]="[20, 50, 100, 500]"
                   (page)="onPage($event)" showFirstLastButtons />
  `,
  styles: `
    .table { width: 100%; }
    .row { cursor: pointer; }
    .row:hover { background: rgba(0, 0, 0, 0.04); }
    .empty { padding: 16px; opacity: 0.7; }
  `,
})
export class DataTable<T> {
  readonly columns = input.required<Column<T>[]>();
  readonly fetch = input.required<(req: PageRequest) => Observable<Page<T>>>();
  /** Change this value to force a reload (e.g. after a filter change). */
  readonly reloadKey = input<unknown>(0);
  readonly testId = input('data-table');
  readonly rowClick = output<T>();

  protected readonly rows = signal<T[]>([]);
  protected readonly total = signal(0);
  protected readonly loading = signal(false);
  protected readonly size = signal(50);
  private page = 0;
  private sort?: string;
  /** In-flight request: a newer load cancels it, so a late response never overwrites newer rows. */
  private pending?: Subscription;

  protected columnKeys(): string[] {
    return this.columns().map((c) => c.key);
  }

  constructor() {
    effect(() => {
      this.reloadKey();
      this.fetch();
      untracked(() => {
        this.page = 0;
        this.load();
      });
    });
  }

  protected onPage(e: PageEvent): void {
    this.page = e.pageIndex;
    this.size.set(e.pageSize);
    this.load();
  }

  protected onSort(s: Sort): void {
    this.sort = s.direction ? `${s.active},${s.direction}` : undefined;
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.pending?.unsubscribe();
    this.pending = this.fetch()({ page: this.page, size: this.size(), sort: this.sort }).subscribe({
      next: (p) => {
        this.rows.set(p.content);
        this.total.set(p.totalElements);
        this.loading.set(false);
      },
      error: () => {
        this.rows.set([]);
        this.total.set(0);
        this.loading.set(false);
      },
    });
  }
}
