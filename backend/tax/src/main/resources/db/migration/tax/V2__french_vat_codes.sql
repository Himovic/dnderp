-- Master data references VAT by its French code (TVA19, TVA9, TVA0): same rates as VAT19/VAT9/VAT0,
-- which remain as aliases. Rates stay dated and editable.
INSERT INTO tax_definition (code, kind, label_fr, label_ar, account_number, active, note)
SELECT 'TVA' || substr(code, 4), kind, label_fr, label_ar, account_number, active, 'Code utilisé par les articles'
FROM tax_definition WHERE code IN ('VAT19', 'VAT9', 'VAT0');

INSERT INTO tax_rate (id, tax_code, valid_from, rate, brackets, minimum, maximum, marginal, legal_reference)
SELECT gen_random_uuid(), 'TVA' || substr(tax_code, 4), valid_from, rate, brackets, minimum, maximum, marginal,
       legal_reference
FROM tax_rate WHERE tax_code IN ('VAT19', 'VAT9', 'VAT0');
