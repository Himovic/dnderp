-- Salary payment and expense reports (phase 9; the PAYROLL scheme exists since V1); accounts parameterised in the schemes and the module parameters.
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'PAYROLL_PAYMENT', 'BQ', 'Virement des salaires',
  '[{"account":"421","side":"DEBIT","amount":"value","partner":true},
    {"accountVar":"bankAccount","side":"CREDIT","amount":"value"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'EXPENSE_REPORT', 'OD', 'Note de frais contrôlée',
  '[{"accountVar":"expenseAccount","side":"DEBIT","amount":"net","analytic":true},
    {"account":"4456","side":"DEBIT","amount":"vat"},
    {"account":"467","side":"CREDIT","amount":"total"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'EXPENSE_PAYMENT', 'BQ', 'Remboursement de note de frais',
  '[{"account":"467","side":"DEBIT","amount":"value"},
    {"accountVar":"bankAccount","side":"CREDIT","amount":"value"}]', now(), 'system', now(), 'system');

-- Payroll is posted per employee: the net due goes to the employee sub-ledger (421, auxiliary EMPLOYEE).
UPDATE posting_scheme SET rules = '[{"account":"631","side":"DEBIT","amount":"gross","analytic":true},
    {"account":"635","side":"DEBIT","amount":"employerContributions","analytic":true},
    {"account":"431","side":"CREDIT","amount":"socialContributions"},
    {"account":"442","side":"CREDIT","amount":"irg"},
    {"account":"421","side":"CREDIT","amount":"net","partner":true}]', updated_at = now(), updated_by = 'system'
WHERE event_type = 'PAYROLL' AND company_id IS NULL;
