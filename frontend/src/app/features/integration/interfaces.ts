import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Column, DataTable, PageRequest } from '../../shared/data-table';
import { Notify } from '../../shared/notify';
import { PageHeader } from '../../shared/page-header';
import { TabNav } from '../../shared/tab-nav';
import { INT_STYLES, INT_TABS, Row, at } from './integration.routes';

interface Sheet {
  code: string; name: string; sourceSystem: string; targetSystem: string; dataDescription: string;
  mode: string; direction: string; handlerKey: string; eventTypes: string; endpointUrl: string; secretEnv: string;
  companyId: string | null; expectedEveryMinutes: number | null; volumePerDay: number | null; securityNotes: string;
  errorHandling: string; maxAttempts: number | null; retryDelaySeconds: number | null; ownerRole: string;
}

const EMPTY: Sheet = {
  code: '', name: '', sourceSystem: '', targetSystem: 'D&D ERP', dataDescription: '', mode: 'API', direction: 'IN',
  handlerKey: '', eventTypes: '', endpointUrl: '', secretEnv: '', companyId: null, expectedEveryMinutes: null,
  volumePerDay: null, securityNotes: '', errorHandling: '', maxAttempts: 5, retryDelaySeconds: 60, ownerRole: 'ERP_ADMIN',
};

/** Interface sheets (Annexe B): flows, systems, mode, volumes, security, errors; active once validated by another user. */
@Component({
  selector: 'erp-int-interfaces',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabNav, PageHeader, DataTable, MatButtonModule, MatIconModule, TranslatePipe],
  template: `
    <erp-tab-nav base="integration" prefix="int" [tabs]="tabs" />
    <erp-page-header [title]="'int.interfaces' | translate" icon="sync_alt" [subtitle]="'int.interfacesHint' | translate">
      <button mat-flat-button (click)="create()" data-testid="int-new-interface"><mat-icon>add</mat-icon>{{ 'int.newInterface' | translate }}</button>
    </erp-page-header>
    @if (form(); as f) {
      <div class="form erp-card" data-testid="int-sheet">
        <label>{{ 'int.code' | translate }}<input [value]="f.code" [disabled]="!!editing()" (input)="set('code', $event)" data-testid="int-f-code" /></label>
        <label>{{ 'int.name' | translate }}<input [value]="f.name" (input)="set('name', $event)" data-testid="int-f-name" /></label>
        <label>{{ 'int.direction' | translate }}
          <select (change)="set('direction', $event)" data-testid="int-f-direction">
            @for (d of ['IN', 'OUT']; track d) { <option [value]="d" [selected]="d === f.direction">{{ 'int.dir.' + d | translate }}</option> }
          </select>
        </label>
        <label>{{ 'int.mode' | translate }}
          <select (change)="set('mode', $event)" data-testid="int-f-mode">
            @for (m of modes; track m) { <option [value]="m" [selected]="m === f.mode">{{ m }}</option> }
          </select>
        </label>
        <label>{{ 'int.source' | translate }}<input [value]="f.sourceSystem" (input)="set('sourceSystem', $event)" data-testid="int-f-source" /></label>
        <label>{{ 'int.target' | translate }}<input [value]="f.targetSystem" (input)="set('targetSystem', $event)" data-testid="int-f-target" /></label>
        @if (f.direction === 'IN') {
          <label>{{ 'int.handler' | translate }}
            <select (change)="set('handlerKey', $event)" data-testid="int-f-handler">
              <option value=""></option>
              @for (h of handlers(); track h) { <option [value]="h" [selected]="h === f.handlerKey">{{ h }}</option> }
            </select>
          </label>
        } @else {
          <label>{{ 'int.eventTypes' | translate }}<input [value]="f.eventTypes" (input)="set('eventTypes', $event)" placeholder="sales.*, inventory.LotStatusChanged" data-testid="int-f-events" /></label>
          <label>{{ 'int.endpoint' | translate }}<input [value]="f.endpointUrl" (input)="set('endpointUrl', $event)" placeholder="https://" data-testid="int-f-endpoint" /></label>
          <label>{{ 'int.secretEnv' | translate }}<input [value]="f.secretEnv" (input)="set('secretEnv', $event)" placeholder="INT_..._SECRET" data-testid="int-f-secret" /></label>
        }
        <label>{{ 'int.expectedEvery' | translate }}<input type="number" min="1" [value]="f.expectedEveryMinutes ?? ''" (input)="setNum('expectedEveryMinutes', $event)" data-testid="int-f-every" /></label>
        <label>{{ 'int.volumePerDay' | translate }}<input type="number" min="0" [value]="f.volumePerDay ?? ''" (input)="setNum('volumePerDay', $event)" /></label>
        <label>{{ 'int.maxAttempts' | translate }}<input type="number" min="1" [value]="f.maxAttempts ?? ''" (input)="setNum('maxAttempts', $event)" data-testid="int-f-attempts" /></label>
        <label>{{ 'int.retryDelay' | translate }}<input type="number" min="1" [value]="f.retryDelaySeconds ?? ''" (input)="setNum('retryDelaySeconds', $event)" /></label>
        <label>{{ 'int.ownerRole' | translate }}<input [value]="f.ownerRole" (input)="set('ownerRole', $event)" data-testid="int-f-owner" /></label>
        <label>{{ 'int.companyScope' | translate }}
          <select (change)="setCompany($event)">
            <option value="" [selected]="!f.companyId">{{ 'int.allCompanies' | translate }}</option>
            @if (company.current(); as c) { <option [value]="c.id" [selected]="c.id === f.companyId">{{ c.code }}</option> }
          </select>
        </label>
        <label class="wide">{{ 'int.data' | translate }}<textarea [value]="f.dataDescription" (input)="set('dataDescription', $event)" data-testid="int-f-data"></textarea></label>
        <label class="wide">{{ 'int.security' | translate }}<textarea [value]="f.securityNotes" (input)="set('securityNotes', $event)"></textarea></label>
        <label class="wide">{{ 'int.errorHandling' | translate }}<textarea [value]="f.errorHandling" (input)="set('errorHandling', $event)"></textarea></label>
        @if (editing(); as e) {
          <p class="wide muted" data-testid="int-sheet-status">
            {{ 'int.status.' + e['status'] | translate }} · {{ 'int.updatedBy' | translate }} {{ e['updated_by'] }} {{ time(e['updated_at']) }}
            @if (e['validated_by']) { · {{ 'int.validatedBy' | translate }} {{ e['validated_by'] }} }
          </p>
        }
        <div class="actions">
          <button mat-flat-button (click)="save()" data-testid="int-save"><mat-icon>save</mat-icon>{{ 'common.save' | translate }}</button>
          @if (editing(); as e) {
            @if (e['status'] === 'PENDING') {
              <button mat-stroked-button (click)="validate(e)" data-testid="int-validate"><mat-icon>verified</mat-icon>{{ 'int.validate' | translate }}</button>
            }
            @if (e['status'] === 'ACTIVE') {
              <input class="grow" [placeholder]="'int.reason' | translate" [value]="reason()" (input)="reason.set($any($event.target).value)" data-testid="int-deactivate-reason" />
              <button mat-stroked-button (click)="deactivate(e)" data-testid="int-deactivate"><mat-icon>block</mat-icon>{{ 'int.deactivate' | translate }}</button>
            }
          }
          <button mat-button (click)="form.set(null)">{{ 'common.cancel' | translate }}</button>
        </div>
      </div>
    }
    <div class="row erp-card">
      <select (change)="direction.set($any($event.target).value)" data-testid="int-filter-direction">
        <option value="">{{ 'int.allDirections' | translate }}</option>
        @for (d of ['IN', 'OUT']; track d) { <option [value]="d">{{ 'int.dir.' + d | translate }}</option> }
      </select>
      <select (change)="status.set($any($event.target).value)" data-testid="int-filter-status">
        <option value="">{{ 'int.allStatuses' | translate }}</option>
        @for (s of statuses; track s) { <option [value]="s">{{ 'int.status.' + s | translate }}</option> }
      </select>
    </div>
    <erp-data-table [columns]="columns" [fetch]="fetch" [reloadKey]="key()" testId="int-interfaces" (rowClick)="edit($event)" />
  `,
  styles: INT_STYLES,
})
export class IntegrationInterfaces {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly translate = inject(TranslateService);
  protected readonly company = inject(CompanyContext);
  protected readonly tabs = INT_TABS;
  protected readonly modes = ['API', 'FILE', 'SMTP', 'BATCH', 'EVENT'];
  protected readonly statuses = ['PENDING', 'ACTIVE', 'INACTIVE'];
  protected readonly direction = signal('');
  protected readonly status = signal('');
  protected readonly reload = signal(0);
  protected readonly form = signal<Sheet | null>(null);
  protected readonly editing = signal<Row | null>(null);
  protected readonly handlers = signal<string[]>([]);
  protected readonly reason = signal('');
  protected readonly time = at;
  protected readonly key = computed(() => `${this.direction()}-${this.status()}-${this.reload()}`);
  protected readonly columns: Column<Row>[] = [
    { key: 'code', label: 'int.code', value: (r) => r['code'] as string },
    { key: 'name', label: 'int.name', value: (r) => r['name'] as string },
    { key: 'direction', label: 'int.direction', value: (r) => this.translate.instant('int.dir.' + r['direction']) },
    { key: 'mode', label: 'int.mode', value: (r) => r['mode'] as string },
    { key: 'flow', label: 'int.flow', value: (r) => `${r['source_system']} → ${r['target_system']}` },
    { key: 'handler', label: 'int.handlerOrEvents', value: (r) => (r['handler_key'] ?? r['event_types'] ?? '') as string },
    { key: 'owner', label: 'int.ownerRole', value: (r) => r['owner_role'] as string },
    { key: 'status', label: 'field.status', value: (r) => this.translate.instant('int.status.' + r['status']), status: (r) => String(r['status']) },
    { key: 'validated', label: 'int.validatedBy', value: (r) => (r['validated_by'] ?? '') as string },
  ];
  protected readonly fetch = (r: PageRequest) =>
    this.api.get<Page<Row>>('integration/interfaces', { direction: this.direction(), status: this.status(), page: r.page, size: r.size });

  constructor() {
    this.api.get<string[]>('integration/handlers').subscribe({ next: (h) => this.handlers.set(h), error: () => this.handlers.set([]) });
  }

  create(): void {
    this.editing.set(null);
    this.form.set({ ...EMPTY });
  }

  edit(r: Row): void {
    this.api.get<Row>(`integration/interfaces/${r['id']}`).subscribe({
      next: (s) => {
        this.editing.set(s);
        this.reason.set('');
        this.form.set({
          code: s['code'] as string, name: s['name'] as string, sourceSystem: s['source_system'] as string,
          targetSystem: s['target_system'] as string, dataDescription: (s['data_description'] ?? '') as string,
          mode: s['mode'] as string, direction: s['direction'] as string, handlerKey: (s['handler_key'] ?? '') as string,
          eventTypes: (s['event_types'] ?? '') as string, endpointUrl: (s['endpoint_url'] ?? '') as string,
          secretEnv: (s['secret_env'] ?? '') as string, companyId: (s['company_id'] ?? null) as string | null,
          expectedEveryMinutes: (s['expected_every_minutes'] ?? null) as number | null,
          volumePerDay: (s['volume_per_day'] ?? null) as number | null, securityNotes: (s['security_notes'] ?? '') as string,
          errorHandling: (s['error_handling'] ?? '') as string, maxAttempts: s['max_attempts'] as number,
          retryDelaySeconds: s['retry_delay_seconds'] as number, ownerRole: s['owner_role'] as string,
        });
      },
      error: (e) => this.notify.error(e),
    });
  }

  set(field: keyof Sheet, e: Event): void {
    const v = (e.target as HTMLInputElement).value;
    this.form.update((f) => (f ? { ...f, [field]: v } : f));
  }

  setNum(field: keyof Sheet, e: Event): void {
    const v = (e.target as HTMLInputElement).value;
    this.form.update((f) => (f ? { ...f, [field]: v === '' ? null : Number(v) } : f));
  }

  setCompany(e: Event): void {
    const v = (e.target as HTMLSelectElement).value;
    this.form.update((f) => (f ? { ...f, companyId: v || null } : f));
  }

  save(): void {
    const f = this.form();
    if (!f) {
      return;
    }
    const body = {
      ...f,
      handlerKey: f.direction === 'IN' ? f.handlerKey || null : null,
      eventTypes: f.direction === 'OUT' ? f.eventTypes || null : null,
      endpointUrl: f.direction === 'OUT' ? f.endpointUrl || null : null,
      secretEnv: f.direction === 'OUT' ? f.secretEnv || null : null,
    };
    const e = this.editing();
    const call = e ? this.api.put<Row>(`integration/interfaces/${e['id']}`, body) : this.api.post<Row>('integration/interfaces', body);
    call.subscribe({
      next: (s) => {
        this.notify.ok('int.saved');
        this.editing.set(s);
        this.reload.update((v) => v + 1);
      },
      error: (err) => this.notify.error(err),
    });
  }

  validate(e: Row): void {
    this.api.post<Row>(`integration/interfaces/${e['id']}/validate`).subscribe({
      next: (s) => {
        this.notify.ok('int.validated');
        this.editing.set(s);
        this.reload.update((v) => v + 1);
      },
      error: (err) => this.notify.error(err),
    });
  }

  deactivate(e: Row): void {
    this.api.post<Row>(`integration/interfaces/${e['id']}/deactivate`, { reason: this.reason() }).subscribe({
      next: (s) => {
        this.notify.ok('int.deactivated');
        this.editing.set(s);
        this.reload.update((v) => v + 1);
      },
      error: (err) => this.notify.error(err),
    });
  }
}
