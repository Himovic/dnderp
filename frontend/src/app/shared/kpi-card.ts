import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';

/** Dashboard indicator: icon, value, label and optional link; tone colours the icon badge. */
@Component({
  selector: 'erp-kpi-card',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatIconModule, RouterLink],
  template: `
    <a class="kpi erp-card" [routerLink]="link() ?? null" [class.clickable]="!!link()" [attr.data-testid]="testId()">
      <span class="badge" [class]="'badge ' + tone()"><mat-icon>{{ icon() }}</mat-icon></span>
      <span class="value">{{ value() ?? '—' }}</span>
      <span class="label">{{ label() }}</span>
      @if (hint()) { <span class="hint">{{ hint() }}</span> }
    </a>
  `,
  styles: `
    .kpi { display: grid; grid-template-columns: auto 1fr; grid-template-rows: auto auto auto; column-gap: 14px;
      align-items: center; color: inherit; text-decoration: none; padding: 18px; transition: transform 120ms ease,
      box-shadow 120ms ease; }
    .clickable:hover { transform: translateY(-2px); box-shadow: var(--erp-shadow-lg); }
    .badge { grid-row: span 3; display: grid; place-items: center; width: 48px; height: 48px; border-radius: 14px;
      background: var(--erp-info-bg); color: var(--erp-info); }
    .badge.ok { background: var(--erp-success-bg); color: var(--erp-success); }
    .badge.warn { background: var(--erp-warning-bg); color: var(--erp-warning); }
    .badge.ko { background: var(--erp-danger-bg); color: var(--erp-danger); }
    .value { font-size: 28px; font-weight: 700; letter-spacing: -0.02em; line-height: 1.1;
      font-variant-numeric: tabular-nums; }
    .label { color: var(--mat-sys-on-surface-variant); font-size: 13px; }
    .hint { font-size: 12px; color: var(--mat-sys-on-surface-variant); opacity: 0.8; }
  `,
})
export class KpiCard {
  readonly icon = input.required<string>();
  readonly label = input.required<string>();
  readonly value = input<string | number | null>();
  readonly hint = input<string>();
  readonly link = input<string>();
  readonly tone = input<'info' | 'ok' | 'warn' | 'ko'>('info');
  readonly testId = input('kpi');
}
