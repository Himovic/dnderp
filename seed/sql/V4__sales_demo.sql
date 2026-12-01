-- Phase 5 demo data (fictitious): default price list and discount grid, a promotion, the Corso shop with its
-- register and walk-in customer, a refrigerated vehicle and its driver, the customer-portal account.

-- Shop of Corso: stock location of the register
INSERT INTO masterdata.warehouse (id, company_id, site_id, code, name, kind, active,
                                  created_at, created_by, updated_at, updated_by) VALUES
 ('20000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000012', 'MAG-CORSO', 'Magasin Corso', 'SHOP', TRUE, now(), 'seed', now(), 'seed');
INSERT INTO masterdata.storage_zone (id, warehouse_id, code, name, kind, temperature_class, temp_min, temp_max,
                                     cold_room_number, active, created_at, created_by, updated_at, updated_by) VALUES
 ('21000000-0000-0000-0000-000000000094', '20000000-0000-0000-0000-000000000003', 'MAGC', 'Vitrines et chambre',
  'SHOP', 'FRESH', 0, 4, NULL, TRUE, now(), 'seed', now(), 'seed');
INSERT INTO masterdata.location (id, zone_id, code, aisle, bay, level_code, capacity_pallets, capacity_kg,
                                 active, blocked, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), '21000000-0000-0000-0000-000000000094', 'MAGC-0' || n, NULL, NULL, NULL, 2, 800, TRUE,
       FALSE, now(), 'seed', now(), 'seed'
FROM generate_series(1, 3) AS n;

-- Walk-in customer of the shops (counter sales)
INSERT INTO masterdata.partner (id, company_id, code, legal_name, legal_form, roles, rc, nif, nis, currency,
                                payment_terms_days, credit_limit, price_group, sales_rep, status, validated_by,
                                validated_at, created_at, created_by, updated_at, updated_by) VALUES
 ('50000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000001', 'C-COMPTOIR',
  'Clients comptoir (démo)', 'AUTRE', 'CUSTOMER', NULL, NULL, NULL, 'DZD', 0, 0, 'DETAIL', NULL, 'ACTIVE',
  'ku-finance', now(), now(), 'seed', now(), 'seed');

-- Default price list (weight-priced cuts per kg, packed goods per unit) and the discount grid
INSERT INTO sales.price_list (id, company_id, code, name, valid_from, status, created_by, created_at, approved_by,
                              approved_at) VALUES
 ('60000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'TARIF-GENERAL',
  'Tarif général (démo)', DATE '2026-01-01', 'ACTIVE', 'ku-commercial', now(), 'direction', now());
INSERT INTO sales.price (price_list_id, item_id, unit_price, price_basis)
SELECT '60000000-0000-0000-0000-000000000001', i.id, p.price, p.basis
FROM masterdata.item i JOIN (VALUES
  ('FF-BOV', 1800.0, 'SECONDARY'), ('ENT-BOV', 2200.0, 'SECONDARY'), ('BAV-BOV', 1700.0, 'SECONDARY'),
  ('QRT-AR-BOV', 1350.0, 'SECONDARY'), ('GIG-OV', 1900.0, 'SECONDARY'), ('EPA-OV', 1650.0, 'SECONDARY'),
  ('HACHE-BOV', 6500.0, 'PRIMARY'), ('PP-1KG', 180.0, 'PRIMARY'), ('HV-1KG', 200.0, 'PRIMARY'),
  ('POIV-1KG', 220.0, 'PRIMARY'), ('MIX-1KG', 210.0, 'PRIMARY')) AS p(code, price, basis) ON p.code = i.code
WHERE i.company_id = '10000000-0000-0000-0000-000000000001';

INSERT INTO sales.discount_rule (id, company_id, price_group, item_id, max_pct, valid_from, created_by, created_at)
VALUES
 (gen_random_uuid(), '10000000-0000-0000-0000-000000000001', NULL, NULL, 5, DATE '2026-01-01', 'ku-commercial', now()),
 (gen_random_uuid(), '10000000-0000-0000-0000-000000000001', 'GROS', NULL, 8, DATE '2026-01-01', 'ku-commercial', now());

INSERT INTO sales.promotion (id, company_id, code, label, item_id, pct, valid_from, valid_to, created_by, created_at)
SELECT gen_random_uuid(), '10000000-0000-0000-0000-000000000001', 'PROMO-PP', 'Petits pois : -10 %', i.id, 10,
       DATE '2026-01-01', DATE '2027-12-31', 'ku-commercial', now()
FROM masterdata.item i WHERE i.code = 'PP-1KG' AND i.company_id = '10000000-0000-0000-0000-000000000001';

-- Register of the Corso shop (cash account 531, cost centre ADM created by the finance set-up)
INSERT INTO pos.register (id, company_id, code, name, location_id, customer_id, cash_account, cost_center)
SELECT '61000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'CAISSE-CORSO-1',
       'Caisse 1 — Magasin Corso', l.id, '50000000-0000-0000-0000-000000000004', '531', 'ADM'
FROM masterdata.location l WHERE l.code = 'MAGC-01';

-- Fleet
INSERT INTO logistics.vehicle (id, company_id, code, plate, capacity_kg, refrigerated, temp_min, temp_max, cost_per_km)
VALUES ('62000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'FRIGO-01',
        '00123-116-35', 3500, TRUE, 0, 4, 45);
INSERT INTO logistics.driver (id, company_id, code, name, license, phone)
VALUES ('62000000-0000-0000-0000-000000000011', '10000000-0000-0000-0000-000000000001', 'CH-01',
        'Ali Benamar (démo)', 'C-000123', '0550 00 00 01');

-- Customer portal account of the wholesaler
INSERT INTO customerportal.portal_account (username, company_id, partner_id, granted_by, granted_at)
VALUES ('client-gros', '10000000-0000-0000-0000-000000000001', '50000000-0000-0000-0000-000000000001',
        'ku-commercial', now());
