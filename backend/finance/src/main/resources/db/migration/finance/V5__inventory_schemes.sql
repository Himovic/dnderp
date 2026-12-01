-- Inventory (phase 4): opening stock taken over at go-live, against a parameterised counter account.
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'INVENTORY_OPENING', 'STK', 'Reprise du stock initial (migration)',
  '[{"accountVar":"stockAccount","side":"DEBIT","amount":"value"},
    {"accountVar":"counterAccount","side":"CREDIT","amount":"value"}]', now(), 'system', now(), 'system');

-- Goods shipped from the warehouse: cost of the goods leaving the stock (expense account parameterised).
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'GOODS_ISSUE', 'STK', 'Sortie de stock expédiée (coût des marchandises)',
  '[{"accountVar":"expenseAccount","side":"DEBIT","amount":"value","analytic":true},
    {"accountVar":"stockAccount","side":"CREDIT","amount":"value"}]', now(), 'system', now(), 'system');
