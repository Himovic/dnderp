-- Spare parts issued to a maintenance work order: maintenance expense (analytic: cost centre of the equipment).
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'MAINTENANCE_CONSUMPTION', 'STK', 'Pièces de rechange consommées par un OT de maintenance',
  '[{"accountVar":"expenseAccount","side":"DEBIT","amount":"value","analytic":true},
    {"accountVar":"stockAccount","side":"CREDIT","amount":"value"}]', now(), 'system', now(), 'system');
