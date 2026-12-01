import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

const TONES: Record<string, string> = {
  APPROVED: 'ok', VALIDATED: 'ok', ACTIVE: 'ok', MATCHED: 'ok', RECEIVED: 'ok', EXECUTED: 'ok', AVAILABLE: 'ok',
  CLOSED: 'ok', DELIVERED: 'ok', PAID: 'ok', ACCEPTED: 'ok', COMPLETED: 'ok', INVOICED: 'ok',
  DRAFT: 'info', SUBMITTED: 'info', ISSUED: 'info', OPEN: 'info', RECORDED: 'info', PLANNED: 'info', CONFIRMED: 'info',
  PARTIALLY_RECEIVED: 'warn', SIGNED_1: 'warn', EXCEPTION: 'warn', QUARANTINE: 'warn', PENDING: 'warn',
  IN_PROGRESS: 'warn', IN_TRANSIT: 'warn', PICKING: 'warn', RELEASED: 'info',
  REJECTED: 'ko', CANCELLED: 'ko', BLOCKED: 'ko', NC: 'ko', EXPIRED: 'ko', DISPOSED: 'ko',
};

/** Coloured status pill: tone derived from the technical status, label already translated. */
@Component({
  selector: 'erp-status',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span [class]="'erp-status ' + tone()">{{ label() }}</span>`,
})
export class StatusChip {
  readonly status = input.required<unknown>();
  readonly label = input.required<string>();
  protected readonly tone = computed(() => TONES[String(this.status())] ?? '');
}
