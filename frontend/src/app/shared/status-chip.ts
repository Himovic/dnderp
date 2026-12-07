import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

const TONES: Record<string, string> = {
  APPROVED: 'ok', VALIDATED: 'ok', ACTIVE: 'ok', MATCHED: 'ok', RECEIVED: 'ok', EXECUTED: 'ok', AVAILABLE: 'ok',
  CLOSED: 'ok', DELIVERED: 'ok', PAID: 'ok', ACCEPTED: 'ok', COMPLETED: 'ok', INVOICED: 'ok',
  DRAFT: 'info', SUBMITTED: 'info', ISSUED: 'info', OPEN: 'info', RECORDED: 'info', PLANNED: 'info', CONFIRMED: 'info',
  PARTIALLY_RECEIVED: 'warn', SIGNED_1: 'warn', EXCEPTION: 'warn', QUARANTINE: 'warn', PENDING: 'warn',
  IN_PROGRESS: 'warn', IN_TRANSIT: 'warn', PICKING: 'warn', RELEASED: 'info',
  DISCOUNT_PENDING: 'warn', PARTIALLY_DELIVERED: 'warn', PARTIALLY_PAID: 'warn', SHIPPED: 'info', POSTED: 'info',
  WON: 'ok', LOST: 'ko', LEAD: 'info', QUALIFIED: 'info', PROPOSAL: 'info', NEGOTIATION: 'warn', CREDITED: 'info',
  CREATED: 'info', PROPOSED: 'info', IN_PEN: 'info', SLAUGHTERED: 'ok', SOLD: 'ok', DEAD: 'ko', ARCHIVED: '',
  SAMPLED: 'info', MEASURED: 'warn', DEROGATION: 'warn', FINANCE_PENDING: 'warn', EXECUTIVE_PENDING: 'warn', DECIDED: 'info',
  PLAN_VALIDATED: 'info', IMPLEMENTED: 'info', REPORTED: 'info', SHORT: '', ACKNOWLEDGED: 'ok', OK: 'ok', OBSOLETE: '', RETIRED: '',
  COMPUTED: 'info', CHECKED: 'info', HIRED: 'ok', EXITING: 'warn', EXITED: '', DONE: 'ok', CALIBRATED: 'info',
  INEFFECTIVE: 'ko', ALARM: 'ko', WARN: 'warn', ALERT: 'ko', OFFLINE: 'warn', CONVERTED: 'ok', DOWN: 'ko',
  PROCESSED: 'ok', PROCESSING: 'warn', DISCARDED: '', INACTIVE: '', RESOLVED: 'ok', REVOKED: 'ko',
  CREDIT_BLOCKED: 'ko', FAILED: 'ko', REJECTED: 'ko', CANCELLED: 'ko', BLOCKED: 'ko', NC: 'ko', EXPIRED: 'ko', DISPOSED: 'ko',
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
