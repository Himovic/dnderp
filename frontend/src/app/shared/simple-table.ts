import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';

/** Column of a {@link SimpleTable}; {@code numeric} columns are right-aligned and formatted as amounts. */
export interface SimpleColumn<T> {
  key: string;
  label: string;
  value: (row: T) => unknown;
  numeric?: boolean;
}

/** Formats an amount with two decimals (BigDecimal values arrive as numbers or strings). */
export function amount(v: unknown): string {
  if (v === null || v === undefined || v === '') {
    return '';
  }
  const n = typeof v === 'number' ? v : Number(v);
  return Number.isNaN(n) ? String(v) : n.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/**
 * Bounded result table (reports computed by the API for a period or a document: trial balance,
 * statements, schedules). Lists of business objects use the paginated {@code DataTable}.
 */
@Component({
  selector: 'erp-simple-table',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslatePipe],
  template: `
    <table class="simple" [attr.data-testid]="testId()">
      <thead><tr>
        @for (c of columns(); track c.key) { <th [class.num]="c.numeric">{{ c.label | translate }}</th> }
      </tr></thead>
      <tbody>
        @for (r of rows(); track $index) {
          <tr data-testid="simple-row" (click)="rowClick.emit(r)" [class.clickable]="clickable()">
            @for (c of columns(); track c.key) {
              <td [class.num]="c.numeric" [attr.data-col]="c.key">{{ c.numeric ? fmt(c.value(r)) : c.value(r) }}</td>
            }
          </tr>
        }
      </tbody>
    </table>
    @if (rows().length === 0) { <p class="empty">{{ 'common.noData' | translate }}</p> }
  `,
  styles: `
    .simple { width: 100%; border-collapse: collapse; }
    th, td { padding: 6px 8px; border-bottom: 1px solid rgba(0, 0, 0, 0.08); text-align: start; }
    .num { text-align: end; font-variant-numeric: tabular-nums; }
    .clickable { cursor: pointer; }
    .empty { padding: 16px; opacity: 0.7; }
  `,
})
export class SimpleTable<T> {
  readonly columns = input.required<SimpleColumn<T>[]>();
  readonly rows = input.required<T[]>();
  readonly testId = input('simple-table');
  readonly clickable = input(false);
  readonly rowClick = output<T>();
  protected readonly fmt = amount;
}
