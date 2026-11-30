/** Navigation catalogue: one lazily-loaded feature area per backend module. */
export interface DomainEntry {
  key: string;
  icon: string;
  phase: number;
}

export interface DomainGroup {
  key: string;
  domains: DomainEntry[];
}

export const DOMAIN_GROUPS: DomainGroup[] = [
  {
    key: 'referential',
    domains: [
      { key: 'masterdata', icon: 'inventory_2', phase: 1 },
      { key: 'admin', icon: 'admin_panel_settings', phase: 1 },
      { key: 'dms', icon: 'folder_open', phase: 1 },
      { key: 'helpdesk', icon: 'support_agent', phase: 1 },
    ],
  },
  {
    key: 'finance',
    domains: [
      { key: 'finance', icon: 'account_balance', phase: 2 },
      { key: 'treasury', icon: 'payments', phase: 2 },
      { key: 'tax', icon: 'receipt_long', phase: 2 },
      { key: 'assets', icon: 'domain', phase: 2 },
      { key: 'budget', icon: 'savings', phase: 2 },
      { key: 'consolidation', icon: 'hub', phase: 2 },
    ],
  },
  {
    key: 'supply',
    domains: [
      { key: 'purchasing', icon: 'shopping_cart', phase: 3 },
      { key: 'importtransit', icon: 'directions_boat', phase: 3 },
      { key: 'supplierportal', icon: 'storefront', phase: 3 },
      { key: 'inventory', icon: 'warehouse', phase: 4 },
      { key: 'warehouse', icon: 'qr_code_scanner', phase: 4 },
    ],
  },
  {
    key: 'sales',
    domains: [
      { key: 'sales', icon: 'sell', phase: 5 },
      { key: 'crm', icon: 'groups', phase: 5 },
      { key: 'pos', icon: 'point_of_sale', phase: 5 },
      { key: 'logistics', icon: 'local_shipping', phase: 5 },
      { key: 'customerportal', icon: 'language', phase: 5 },
      { key: 'livestock', icon: 'agriculture', phase: 6 },
    ],
  },
  {
    key: 'operations',
    domains: [
      { key: 'production', icon: 'precision_manufacturing', phase: 6 },
      { key: 'planning', icon: 'calendar_month', phase: 6 },
      { key: 'quality', icon: 'verified', phase: 7 },
      { key: 'coldchain', icon: 'ac_unit', phase: 7 },
      { key: 'maintenance', icon: 'build', phase: 8 },
    ],
  },
  {
    key: 'people',
    domains: [
      { key: 'hr', icon: 'badge', phase: 9 },
      { key: 'payroll', icon: 'request_quote', phase: 9 },
      { key: 'expenses', icon: 'receipt', phase: 9 },
    ],
  },
  {
    key: 'steering',
    domains: [
      { key: 'bi', icon: 'insights', phase: 10 },
      { key: 'integration', icon: 'sync_alt', phase: 11 },
      { key: 'ai', icon: 'psychology', phase: 11 },
    ],
  },
];

export const ALL_DOMAINS: DomainEntry[] = DOMAIN_GROUPS.flatMap((g) => g.domains);
