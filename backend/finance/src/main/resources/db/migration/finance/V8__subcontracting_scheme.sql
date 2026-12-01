-- Subcontracting service accrued to work in progress against invoices not yet received from the subcontractor.
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'PRODUCTION_SUBCONTRACT', 'STK', 'Prestation de sous-traitance incorporée à l''encours',
  '[{"accountVar":"wipAccount","side":"DEBIT","amount":"value"},
    {"accountVar":"accrualAccount","side":"CREDIT","amount":"value","partner":true}]', now(), 'system', now(), 'system');
