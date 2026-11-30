-- D&D ERP — FICTITIOUS finance demonstration data (phase 2). Fabricated RIBs that only pass the key check.
-- The chart of accounts and fiscal year are created from the finance set-up screen (SCF template), so that
-- the demonstration also shows the initialisation; treasury data below only references account numbers.

-- Supplier bank account already confirmed by call-back (entered by the accountant 90 days ago).
INSERT INTO masterdata.partner_bank_account (id, partner_id, bank_name, rib, currency, status, entered_by, entered_at,
                                             callback_by, callback_at, callback_note, created_at, created_by,
                                             updated_at, updated_by) VALUES
 ('51000000-0000-0000-0000-000000000011', '50000000-0000-0000-0000-000000000011', 'BNA (démo)',
  '00200123000077777783', 'DZD', 'ACTIVE', 'comptable', now() - interval '90 days', 'ku-finance',
  now() - interval '89 days', 'Contre-appel au standard du fournisseur (démo)', now(), 'seed', now(), 'seed');

-- Company bank account and signing mandates (Direction up to 50 M DZD, DAF up to 10 M DZD)
INSERT INTO treasury.bank_account (id, company_id, code, bank_name, rib, currency, gl_account, created_by, created_at)
VALUES ('52000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'BNA-CORSO',
        'BNA agence Corso (démo)', '00200123000011111138', 'DZD', '512', 'seed', now());

INSERT INTO treasury.signatory_mandate (id, bank_account_id, username, max_amount, valid_from, created_by, created_at)
VALUES
 (gen_random_uuid(), '52000000-0000-0000-0000-000000000001', 'direction', 50000000, DATE '2026-01-01', 'seed', now()),
 (gen_random_uuid(), '52000000-0000-0000-0000-000000000001', 'daf', 10000000, DATE '2026-01-01', 'seed', now());
