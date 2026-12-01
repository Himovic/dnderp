import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/** Page title with optional icon, subtitle and right-aligned actions (projected content). */
@Component({
  selector: 'erp-page-header',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatIconModule],
  template: `
    <header class="ph">
      @if (icon()) { <span class="ph-icon"><mat-icon>{{ icon() }}</mat-icon></span> }
      <div class="ph-text">
        <h1>{{ title() }}</h1>
        @if (subtitle()) { <p>{{ subtitle() }}</p> }
      </div>
      <div class="ph-actions"><ng-content /></div>
    </header>
  `,
  styles: `
    .ph { display: flex; align-items: center; gap: 14px; margin: 4px 0 20px; }
    .ph-icon { display: grid; place-items: center; width: 44px; height: 44px; border-radius: 12px;
      background: var(--mat-sys-primary-container); color: var(--mat-sys-on-primary-container); flex: none; }
    .ph-text { flex: 1; min-width: 0; }
    h1 { margin: 0; }
    p { margin: 2px 0 0; color: var(--mat-sys-on-surface-variant); font-size: 14px; }
    .ph-actions { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
  `,
})
export class PageHeader {
  readonly title = input.required<string>();
  readonly subtitle = input<string>();
  readonly icon = input<string>();
}
