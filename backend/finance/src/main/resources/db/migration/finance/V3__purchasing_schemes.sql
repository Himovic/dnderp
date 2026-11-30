-- Posting schemes used by the purchasing module (editable like every scheme).
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'PURCHASE_RECEIPT', 'ACH', 'Réception achat (stock ou charge / factures non parvenues)',
  '[{"accountVar":"receiptAccount","side":"DEBIT","amount":"value","analytic":true},
    {"account":"408","side":"CREDIT","amount":"value","partner":true}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'SUPPLIER_INVOICE_MATCHED', 'ACH',
  'Facture fournisseur rapprochée (solde des factures non parvenues, écart de prix, TVA)',
  '[{"account":"408","side":"DEBIT","amount":"received","partner":true},
    {"accountVar":"varianceAccount","side":"DEBIT","amount":"variance","analytic":true},
    {"account":"4456","side":"DEBIT","amount":"vat"},
    {"account":"401","side":"CREDIT","amount":"gross","partner":true,"dueDate":true}]', now(), 'system', now(), 'system');
