import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiClient, Page } from '../../core/api/api-client';
import { CompanyContext } from '../../core/context/company-context';
import { Notify } from '../../shared/notify';
import { Row } from './warehouse.routes';

/** A count entry or a task confirmation waiting to be synchronised (offline terminal). */
interface Pending {
  kind: 'count' | 'putaway';
  target: string;
  body: Record<string, unknown>;
  label: string;
}

const QUEUE_KEY = 'erp.mobile.queue';

interface BarcodeDetectorLike {
  detect(source: CanvasImageSource): Promise<{ rawValue: string }[]>;
}

/**
 * Mobile terminal (PWA, ADR 0012): large touch targets, keyboard-wedge or camera scanning (BarcodeDetector),
 * putaway confirmation and blind counting. Operations are queued locally with a client reference and synchronised
 * when the network is back; the API ignores an operation already applied (SCE-022).
 */
@Component({
  selector: 'erp-mobile',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, MatButtonModule, MatButtonToggleModule, MatIconModule, TranslatePipe],
  template: `
    <div class="terminal">
      <header>
        <mat-button-toggle-group [value]="mode()" (change)="mode.set($event.value)">
          <mat-button-toggle value="count" data-testid="mobile-mode-count"><mat-icon>fact_check</mat-icon>{{ 'wms.mobileCount' | translate }}</mat-button-toggle>
          <mat-button-toggle value="putaway" data-testid="mobile-mode-putaway"><mat-icon>move_to_inbox</mat-icon>{{ 'wms.mobilePutaway' | translate }}</mat-button-toggle>
        </mat-button-toggle-group>
        <span class="net" [class.off]="!online()" data-testid="mobile-network">
          <mat-icon>{{ online() ? 'wifi' : 'wifi_off' }}</mat-icon>{{ (online() ? 'wms.online' : 'wms.offline') | translate }}</span>
      </header>

      @if (mode() === 'count') {
        <label>{{ 'wms.countSession' | translate }}
          <select [(ngModel)]="sessionId" (ngModelChange)="loadSession()" data-testid="mobile-session">
            @for (s of sessions(); track s['id']) { <option [value]="s['id']">{{ s['number'] }} — {{ s['zone_code'] ?? '*' }}</option> }
          </select></label>
        <div class="scan">
          <input [(ngModel)]="scanLocation" [placeholder]="'wms.scanLocation' | translate" data-testid="mobile-location" />
          <input [(ngModel)]="scanLot" [placeholder]="'wms.scanLot' | translate" data-testid="mobile-lot" />
          <button mat-icon-button (click)="camera('lot')" [attr.aria-label]="'wms.camera' | translate"><mat-icon>photo_camera</mat-icon></button>
        </div>
        @if (current(); as l) {
          <div class="erp-card line" data-testid="mobile-line">{{ l['location_code'] }} · {{ l['item_code'] }} · {{ l['lot_number'] }}</div>
        }
        <div class="qty">
          <input type="number" inputmode="decimal" [(ngModel)]="countQty" [placeholder]="'field.pieces' | translate" data-testid="mobile-qty" />
          <input type="number" inputmode="decimal" [(ngModel)]="countWeight" [placeholder]="'field.realWeight' | translate" data-testid="mobile-weight" />
        </div>
        <button mat-flat-button class="big" (click)="queueCount()" data-testid="mobile-count-add">{{ 'wms.record' | translate }}</button>
      } @else {
        @for (t of tasks(); track t['id']) {
          <div class="erp-card task" data-testid="mobile-task">
            <strong>{{ t['item_code'] }} · {{ t['lot_number'] }}</strong>
            <span>{{ t['from_location_code'] }} → <b>{{ t['to_location_code'] }}</b></span>
            <input [(ngModel)]="taskScans[$any(t['id'])]" [placeholder]="'wms.scanLocation' | translate" data-testid="mobile-task-scan" />
            <button mat-flat-button class="big" (click)="queuePutaway(t)" data-testid="mobile-task-confirm">{{ 'wms.confirm' | translate }}</button>
          </div>
        } @empty { <p class="muted">{{ 'common.noData' | translate }}</p> }
      }

      <footer>
        <span data-testid="mobile-pending">{{ 'wms.pending' | translate: { n: queue().length } }}</span>
        <button mat-stroked-button (click)="sync()" [disabled]="!queue().length" data-testid="mobile-sync"><mat-icon>sync</mat-icon>{{ 'wms.sync' | translate }}</button>
      </footer>
      <video #video [hidden]="!scanning()" autoplay playsinline muted class="video"></video>
    </div>
  `,
  styles: `.terminal { max-width: 560px; margin: 0 auto; display: flex; flex-direction: column; gap: 14px; }
    header, footer { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
    .net { display: flex; align-items: center; gap: 4px; color: var(--erp-success); } .net.off { color: var(--erp-danger); }
    input, select { width: 100%; font-size: 20px; padding: 14px; border-radius: 12px; box-sizing: border-box;
      border: 1px solid var(--mat-sys-outline-variant); background: var(--mat-sys-surface-container); color: inherit; }
    label { display: flex; flex-direction: column; gap: 6px; } .scan, .qty { display: flex; gap: 8px; align-items: center; }
    .big { height: 56px; font-size: 18px; } .line, .task { padding: 14px 16px; display: flex; flex-direction: column; gap: 8px; }
    .muted { color: var(--mat-sys-on-surface-variant); } .video { width: 100%; border-radius: 12px; }`,
})
export class Mobile implements OnInit {
  private readonly api = inject(ApiClient);
  private readonly notify = inject(Notify);
  private readonly company = inject(CompanyContext);
  private readonly destroy = inject(DestroyRef);
  protected readonly mode = signal<'count' | 'putaway'>('count');
  protected readonly online = signal(navigator.onLine);
  protected readonly queue = signal<Pending[]>(JSON.parse(localStorage.getItem(QUEUE_KEY) ?? '[]'));
  protected readonly sessions = signal<Row[]>([]);
  protected readonly lines = signal<Row[]>([]);
  protected readonly tasks = signal<Row[]>([]);
  protected readonly current = signal<Row | null>(null);
  protected readonly scanning = signal(false);
  protected sessionId = '';
  protected scanLocation = '';
  protected scanLot = '';
  protected countQty: number | null = null;
  protected countWeight: number | null = null;
  protected taskScans: Record<string, string> = {};

  ngOnInit(): void {
    const up = () => {
      this.online.set(true);
      this.sync();
    };
    const down = () => this.online.set(false);
    window.addEventListener('online', up);
    window.addEventListener('offline', down);
    this.destroy.onDestroy(() => {
      window.removeEventListener('online', up);
      window.removeEventListener('offline', down);
    });
    const companyId = this.company.current()?.id;
    if (companyId) {
      this.api.get<Page<Row>>(`inventory/companies/${companyId}/counts`, { size: 50 }).subscribe((p) =>
        this.sessions.set(p.content.filter((s) => s['status'] === 'OPEN')));
      this.api.get<Page<Row>>(`warehouse/companies/${companyId}/tasks`, { kind: 'PUTAWAY', status: 'OPEN', size: 100 })
        .subscribe((p) => this.tasks.set(p.content));
    }
  }

  loadSession(): void {
    this.api.get<Row>(`inventory/counts/${this.sessionId}`).subscribe({
      next: (s) => this.lines.set((s['lines'] as Row[]) ?? []),
      error: (e) => this.notify.error(e),
    });
  }

  private save(q: Pending[]): void {
    localStorage.setItem(QUEUE_KEY, JSON.stringify(q));
    this.queue.set(q);
  }

  queueCount(): void {
    const line = this.lines().find((l) => l['location_code'] === this.scanLocation.trim()
      && l['lot_number'] === this.scanLot.trim());
    this.current.set(line ?? null);
    if (!line) {
      this.notify.error({ error: { detail: `${this.scanLocation} / ${this.scanLot} ?` } });
      return;
    }
    const entry = { lineId: line['id'], countedPrimary: this.countQty, countedSecondary: this.countWeight };
    this.save([...this.queue(), { kind: 'count', target: this.sessionId, label: `${this.scanLocation} ${this.scanLot}`,
      body: { ...entry, clientRef: crypto.randomUUID() } }]);
    this.scanLot = '';
    this.countQty = null;
    this.countWeight = null;
    if (this.online()) {
      this.sync();
    }
  }

  queuePutaway(t: Row): void {
    const id = t['id'] as string;
    this.save([...this.queue(), { kind: 'putaway', target: id, label: String(t['number']),
      body: { locationCode: this.taskScans[id] || t['to_location_code'], clientRef: crypto.randomUUID() } }]);
    this.tasks.update((list) => list.filter((x) => x['id'] !== id));
    if (this.online()) {
      this.sync();
    }
  }

  /** Sends the queued operations in order; a failure keeps the operation (and the following ones) queued. */
  async sync(): Promise<void> {
    const pending = [...this.queue()];
    while (pending.length) {
      const op = pending[0];
      try {
        if (op.kind === 'count') {
          await firstValueFrom(this.api.post(`inventory/counts/${op.target}/entries`, { entries: [op.body] }));
        } else {
          await firstValueFrom(this.api.post(`warehouse/tasks/${op.target}/confirm`, op.body));
        }
        pending.shift();
        this.save([...pending]);
      } catch (e) {
        const status = (e as { status?: number }).status ?? 0;
        if (status === 0) {
          this.online.set(false);
          return;
        }
        this.notify.error(e);
        pending.shift();
        this.save([...pending]);
      }
    }
    this.notify.ok('wms.synced');
  }

  /** Camera scan where the browser supports the Barcode Detection API; otherwise the scanner acts as a keyboard. */
  async camera(target: 'lot' | 'location'): Promise<void> {
    const Detector = (window as unknown as { BarcodeDetector?: new () => BarcodeDetectorLike }).BarcodeDetector;
    if (!Detector || !navigator.mediaDevices) {
      this.notify.error({ error: { detail: 'BarcodeDetector' } });
      return;
    }
    const video = document.querySelector<HTMLVideoElement>('video');
    if (!video) {
      return;
    }
    const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
    video.srcObject = stream;
    this.scanning.set(true);
    const detector = new Detector();
    const stop = () => {
      stream.getTracks().forEach((tr) => tr.stop());
      this.scanning.set(false);
    };
    for (let i = 0; i < 100; i++) {
      await new Promise((r) => setTimeout(r, 200));
      const codes = await detector.detect(video).catch(() => []);
      if (codes.length) {
        const value = codes[0].rawValue;
        if (target === 'lot') {
          this.scanLot = value;
        } else {
          this.scanLocation = value;
        }
        break;
      }
    }
    stop();
  }
}
