-- D&D ERP — FICTITIOUS purchasing demonstration data (phase 3).
-- Approved reference budget of the current year (all cost centres) so that requisitions can be
-- committed, and the supplier portal account of the demo user fournisseur-emb (Emballages Sahel).
INSERT INTO budget.budget_version (id, company_id, fiscal_year, code, label, status, reference, prepared_by,
                                   prepared_at, validated_by, validated_at)
VALUES ('70000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001',
        EXTRACT(YEAR FROM current_date)::int, 'B0', 'Budget initial (démo)', 'APPROVED', TRUE, 'cdg', now(),
        'direction', now());

INSERT INTO budget.budget_line (version_id, account_prefix, cost_center, month, amount)
SELECT '70000000-0000-0000-0000-000000000001', p.prefix, '', m, p.monthly
FROM (VALUES ('31', 2500000.00), ('326', 500000.00), ('30', 1000000.00), ('60', 300000.00), ('61', 200000.00),
             ('62', 200000.00)) AS p(prefix, monthly)
CROSS JOIN generate_series(1, 12) AS m;

INSERT INTO supplierportal.portal_account (username, company_id, partner_id, granted_by, granted_at)
VALUES ('fournisseur-emb', '10000000-0000-0000-0000-000000000001', '50000000-0000-0000-0000-000000000011',
        'ku-achats', now());
