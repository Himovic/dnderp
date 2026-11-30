-- Posting schemes for asset disposals (assets module), editable like every scheme.
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'ASSET_DISPOSAL', 'IMMO', 'Sortie d''immobilisation (amortissements, VNC, valeur brute)',
  '[{"accountVar":"depreciationAccount","side":"DEBIT","amount":"accumulated"},
    {"account":"652","side":"DEBIT","amount":"netBookValue","analytic":true},
    {"accountVar":"assetAccount","side":"CREDIT","amount":"cost"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'ASSET_SALE', 'IMMO', 'Produit de cession d''immobilisation',
  '[{"account":"467","side":"DEBIT","amount":"proceeds","partner":true},
    {"account":"752","side":"CREDIT","amount":"proceeds","analytic":true}]', now(), 'system', now(), 'system');
