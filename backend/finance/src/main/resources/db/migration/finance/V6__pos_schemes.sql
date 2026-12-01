-- Points of sale (phase 5): daily sales (Z) and cash variances, accounts parameterised by register.
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'POS_DAILY_SALES', 'VTE', 'Ventes comptoir du jour (Z de caisse)',
  '[{"accountVar":"cashAccount","side":"DEBIT","amount":"gross"},
    {"accountVar":"revenueAccount","side":"CREDIT","amount":"net","analytic":true},
    {"account":"4457","side":"CREDIT","amount":"vat"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'POS_CASH_VARIANCE', 'CAI', 'Écart de caisse',
  '[{"accountVar":"lossAccount","side":"DEBIT","amount":"loss","analytic":true},
    {"accountVar":"cashAccount","side":"CREDIT","amount":"loss"},
    {"accountVar":"cashAccount","side":"DEBIT","amount":"gain"},
    {"accountVar":"gainAccount","side":"CREDIT","amount":"gain","analytic":true}]', now(), 'system', now(), 'system');
