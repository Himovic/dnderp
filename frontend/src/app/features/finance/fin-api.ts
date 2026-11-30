/** Shapes of the finance API used by the screens. */
export interface Account {
  id: string;
  number: string;
  labelFr: string;
  labelAr: string | null;
  accountClass: number;
  auxiliary: string;
  analyticRequired: boolean;
}

export interface EntryLine {
  id: string;
  lineNo: number;
  accountId: string;
  partnerId: string | null;
  description: string | null;
  debit: number;
  credit: number;
  lettering: string | null;
  analytics: Record<string, number>;
}

export interface Entry {
  id: string;
  number: string | null;
  status: string;
  date: string;
  reference: string | null;
  description: string;
  totalDebit: number;
  totalCredit: number;
  sourceType: string | null;
  reversalOf: string | null;
  reversedBy: string | null;
  createdBy: string;
  validatedBy: string | null;
  lines: EntryLine[];
}

export const FIN_TABS = ['entries', 'reports', 'closing', 'setup'];

export function yearStart(): string {
  return `${new Date().getFullYear()}-01-01`;
}

export function today(): string {
  return new Date().toISOString().substring(0, 10);
}
