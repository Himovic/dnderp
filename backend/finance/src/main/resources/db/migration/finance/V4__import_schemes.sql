-- Import files: landed costs capitalised in stock and deductible import VAT (editable schemes).
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'LANDED_COST', 'ACH', 'Frais d''approche à l''import incorporés au coût d''entrée',
  '[{"accountVar":"stockAccount","side":"DEBIT","amount":"amount","analytic":true},
    {"accountVar":"counterAccount","side":"CREDIT","amount":"amount","partner":true}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'IMPORT_VAT', 'ACH', 'TVA à l''importation déductible',
  '[{"account":"4456","side":"DEBIT","amount":"vat"},
    {"accountVar":"counterAccount","side":"CREDIT","amount":"vat","partner":true}]', now(), 'system', now(), 'system');
