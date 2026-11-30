-- D&D ERP — FICTITIOUS demonstration data set for INALCA Algérie (phase 1 baseline).
-- No real identifiers: RC/NIF/NIS/RIB values are fabricated and only pass format/key checks.
-- Applied only when erp.seed.locations includes classpath:seed (docker-compose DEV default).

-- Company and sites -------------------------------------------------------------------------------
INSERT INTO platform.company (id, code, name, currency, timezone, weekend_days, fiscal_year_start_month, country,
                              active, created_at, created_by, updated_at, updated_by)
VALUES ('10000000-0000-0000-0000-000000000001', 'INALCA-DZ', 'INALCA Algérie (démo)', 'DZD', 'Africa/Algiers',
        'FRIDAY,SATURDAY', 1, 'DZ', TRUE, now(), 'seed', now(), 'seed');

INSERT INTO platform.site (id, company_id, code, name, kind, wilaya, commune, address, active,
                           created_at, created_by, updated_at, updated_by) VALUES
 ('10000000-0000-0000-0000-000000000011', '10000000-0000-0000-0000-000000000001', 'CORSO', 'Corso — site principal',
  'PLANT', 'Boumerdès', 'Corso', 'Zone d''activité de Corso (démo)', TRUE, now(), 'seed', now(), 'seed'),
 ('10000000-0000-0000-0000-000000000012', '10000000-0000-0000-0000-000000000001', 'MAG-CORSO', 'Magasin Corso',
  'SHOP', 'Boumerdès', 'Corso', NULL, TRUE, now(), 'seed', now(), 'seed'),
 ('10000000-0000-0000-0000-000000000013', '10000000-0000-0000-0000-000000000001', 'MAG-BORDJ', 'Magasin Bordj Menaiel',
  'SHOP', 'Boumerdès', 'Bordj Menaiel', NULL, TRUE, now(), 'seed', now(), 'seed'),
 ('10000000-0000-0000-0000-000000000014', '10000000-0000-0000-0000-000000000001', 'MAG-BOUDOUAOU', 'Magasin Boudouaou',
  'SHOP', 'Boumerdès', 'Boudouaou', NULL, TRUE, now(), 'seed', now(), 'seed');

-- 2026 public holidays (religious dates are estimates, to be confirmed every year by the administrator)
INSERT INTO platform.holiday (id, company_id, holiday_date, label, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), '10000000-0000-0000-0000-000000000001', d::date, l, now(), 'seed', now(), 'seed'
FROM (VALUES ('2026-01-01', 'Nouvel an'), ('2026-01-12', 'Yennayer'), ('2026-03-20', 'Aïd el-Fitr (à confirmer)'),
             ('2026-03-21', 'Aïd el-Fitr (à confirmer)'), ('2026-05-01', 'Fête du travail'),
             ('2026-05-27', 'Aïd el-Adha (à confirmer)'), ('2026-05-28', 'Aïd el-Adha (à confirmer)'),
             ('2026-06-16', 'Awal Muharram (à confirmer)'), ('2026-06-25', 'Achoura (à confirmer)'),
             ('2026-07-05', 'Fête de l''indépendance'), ('2026-08-25', 'Mawlid (à confirmer)'),
             ('2026-11-01', 'Fête de la Révolution')) AS h(d, l);

-- Logistics organisation: Corso warehouse, 14 cold rooms, quarantine, NC isolation, dry storage -----
INSERT INTO masterdata.warehouse (id, company_id, site_id, code, name, kind, active,
                                  created_at, created_by, updated_at, updated_by) VALUES
 ('20000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000011', 'CORSO-CF', 'Corso — chambres froides', 'CENTRAL', TRUE, now(), 'seed', now(), 'seed'),
 ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000011', 'CORSO-SEC', 'Corso — stockage sec (1 400 m²)', 'CENTRAL', TRUE, now(), 'seed', now(), 'seed');

INSERT INTO masterdata.storage_zone (id, warehouse_id, code, name, kind, temperature_class, temp_min, temp_max,
                                     cold_room_number, active, created_at, created_by, updated_at, updated_by)
SELECT ('21000000-0000-0000-0000-0000000000' || lpad(n::text, 2, '0'))::uuid, '20000000-0000-0000-0000-000000000001',
       'CF' || lpad(n::text, 2, '0'), 'Chambre froide ' || n, 'STORAGE',
       CASE WHEN n <= 8 THEN 'FRESH' ELSE 'FROZEN' END,
       CASE WHEN n <= 8 THEN 0 ELSE -25 END, CASE WHEN n <= 8 THEN 4 ELSE -18 END, n, TRUE,
       now(), 'seed', now(), 'seed'
FROM generate_series(1, 14) AS n;

INSERT INTO masterdata.storage_zone (id, warehouse_id, code, name, kind, temperature_class, temp_min, temp_max,
                                     cold_room_number, active, created_at, created_by, updated_at, updated_by) VALUES
 ('21000000-0000-0000-0000-000000000090', '20000000-0000-0000-0000-000000000001', 'QUAR', 'Quarantaine', 'QUARANTINE',
  'FRESH', 0, 4, NULL, TRUE, now(), 'seed', now(), 'seed'),
 ('21000000-0000-0000-0000-000000000091', '20000000-0000-0000-0000-000000000001', 'NC', 'Isolement non-conformités',
  'NC_ISOLATION', 'FRESH', 0, 4, NULL, TRUE, now(), 'seed', now(), 'seed'),
 ('21000000-0000-0000-0000-000000000092', '20000000-0000-0000-0000-000000000001', 'QUAI', 'Quai d''expédition', 'DOCK',
  'FRESH', 0, 8, NULL, TRUE, now(), 'seed', now(), 'seed'),
 ('21000000-0000-0000-0000-000000000093', '20000000-0000-0000-0000-000000000002', 'SEC', 'Stockage sec', 'STORAGE',
  'DRY', NULL, NULL, NULL, TRUE, now(), 'seed', now(), 'seed');

-- 4 aisles x 5 bays x 3 levels per cold room, 120 dry locations
INSERT INTO masterdata.location (id, zone_id, code, aisle, bay, level_code, capacity_pallets, capacity_kg,
                                 active, blocked, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), z.id, z.code || '-A' || a || '-' || lpad(b::text, 2, '0') || '-' || l,
       'A' || a, lpad(b::text, 2, '0'), l::text, 1, 1000, TRUE, FALSE, now(), 'seed', now(), 'seed'
FROM masterdata.storage_zone z, generate_series(1, 4) a, generate_series(1, 5) b, generate_series(1, 3) l
WHERE z.warehouse_id = '20000000-0000-0000-0000-000000000001' AND z.kind = 'STORAGE';

INSERT INTO masterdata.location (id, zone_id, code, aisle, bay, level_code, capacity_pallets, capacity_kg,
                                 active, blocked, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), z.id, z.code || '-' || lpad(n::text, 2, '0'), NULL, NULL, NULL, 10, 8000, TRUE, FALSE,
       now(), 'seed', now(), 'seed'
FROM masterdata.storage_zone z, generate_series(1, 4) n
WHERE z.kind IN ('QUARANTINE', 'NC_ISOLATION', 'DOCK');

INSERT INTO masterdata.location (id, zone_id, code, aisle, bay, level_code, capacity_pallets, capacity_kg,
                                 active, blocked, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), '21000000-0000-0000-0000-000000000093', 'SEC-' || r || '-' || lpad(n::text, 2, '0'),
       r, lpad(n::text, 2, '0'), '1', 2, 1500, TRUE, FALSE, now(), 'seed', now(), 'seed'
FROM unnest(ARRAY['R1', 'R2', 'R3', 'R4', 'R5', 'R6']) r, generate_series(1, 20) n;

-- Item families -------------------------------------------------------------------------------------
INSERT INTO masterdata.item_family (id, company_id, parent_id, code, name_fr, name_ar, path, depth,
                                    created_at, created_by, updated_at, updated_by) VALUES
 ('30000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', NULL, 'VIANDE', 'Viandes', 'لحوم', '/VIANDE/', 0, now(), 'seed', now(), 'seed'),
 ('30000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', 'BOVIN', 'Bovin', 'أبقار', '/VIANDE/BOVIN/', 1, now(), 'seed', now(), 'seed'),
 ('30000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', 'OVIN', 'Ovin', 'أغنام', '/VIANDE/OVIN/', 1, now(), 'seed', now(), 'seed'),
 ('30000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', 'SSPROD', 'Sous-produits', 'منتجات ثانوية', '/VIANDE/SSPROD/', 1, now(), 'seed', now(), 'seed'),
 ('30000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000001', NULL, 'LEGUMES', 'Légumes surgelés', 'خضر مجمدة', '/LEGUMES/', 0, now(), 'seed', now(), 'seed'),
 ('30000000-0000-0000-0000-000000000006', '10000000-0000-0000-0000-000000000001', NULL, 'EMBALLAGE', 'Emballages', 'تغليف', '/EMBALLAGE/', 0, now(), 'seed', now(), 'seed');

-- Validated items (status ACTIVE). Catch-weight cuts are managed in parcels + real kg.
INSERT INTO masterdata.item (id, company_id, code, name_fr, name_ar, family_id, item_type, stock_uom, sales_uom,
                             weight_uom, catch_weight, nominal_weight, weight_tolerance_pct, storage_condition,
                             temp_min, temp_max, shelf_life_days, shelf_life_type, lot_managed, picking_policy,
                             vat_code, account_category, status, submitted_by, validated_by, validated_at,
                             created_at, created_by, updated_at, updated_by)
SELECT ('40000000-0000-0000-0000-0000000000' || lpad(row_number() OVER ()::text, 2, '0'))::uuid,
       '10000000-0000-0000-0000-000000000001', code, name_fr, name_ar,
       (SELECT id FROM masterdata.item_family f WHERE f.code = fam), typ, uom, uom, 'KG', cw, nw::numeric,
       tol::numeric, stor, tmin::numeric, tmax::numeric, life, lt, TRUE,
       CASE WHEN typ = 'PACKAGING' THEN 'FIFO' ELSE 'FEFO' END, 'TVA19', cat, 'ACTIVE', 'seed', 'ku-stocks', now(),
       now(), 'seed', now(), 'seed'
FROM (VALUES
  ('CARC-BOV', 'Carcasse bovine', 'ذبيحة بقر', 'BOVIN', 'CARCASS', 'PCE', TRUE, 280, 25, 'FRESH', 0, 4, 10, 'DLC', 'MATIERE'),
  ('QRT-AR-BOV', 'Quartier arrière bovin', 'ربع خلفي بقر', 'BOVIN', 'CARCASS', 'PCE', TRUE, 75, 20, 'FRESH', 0, 4, 10, 'DLC', 'MATIERE'),
  ('FF-BOV', 'Faux-filet de bœuf sous vide', 'فو فيليه بقر', 'BOVIN', 'CUT', 'COL', TRUE, 5, 10, 'FRESH', 0, 4, 21, 'DLC', 'PRODUIT'),
  ('ENT-BOV', 'Entrecôte de bœuf sous vide', 'أنتركوت بقر', 'BOVIN', 'CUT', 'COL', TRUE, 5, 10, 'FRESH', 0, 4, 21, 'DLC', 'PRODUIT'),
  ('BAV-BOV', 'Bavette d''aloyau', 'بافيت', 'BOVIN', 'CUT', 'COL', TRUE, 4, 12, 'FRESH', 0, 4, 21, 'DLC', 'PRODUIT'),
  ('HACHE-BOV', 'Viande hachée de bœuf 5 kg surgelée', 'لحم مفروم مجمد', 'BOVIN', 'FINISHED', 'COL', TRUE, 5, 2, 'FROZEN', -25, -18, 365, 'DDM', 'PRODUIT'),
  ('CARC-OV', 'Carcasse ovine', 'ذبيحة غنم', 'OVIN', 'CARCASS', 'PCE', TRUE, 20, 25, 'FRESH', 0, 4, 8, 'DLC', 'MATIERE'),
  ('GIG-OV', 'Gigot d''agneau', 'فخذ خروف', 'OVIN', 'CUT', 'PCE', TRUE, 2.5, 20, 'FRESH', 0, 4, 10, 'DLC', 'PRODUIT'),
  ('EPA-OV', 'Épaule d''agneau', 'كتف خروف', 'OVIN', 'CUT', 'PCE', TRUE, 2, 20, 'FRESH', 0, 4, 10, 'DLC', 'PRODUIT'),
  ('OS-BOV', 'Os de bœuf', 'عظام بقر', 'SSPROD', 'BY_PRODUCT', 'KG', FALSE, 1, NULL, 'FRESH', 0, 4, 3, 'DLC', 'SOUSPRODUIT'),
  ('GRAS-BOV', 'Gras de parage', 'شحم', 'SSPROD', 'BY_PRODUCT', 'KG', FALSE, 1, NULL, 'FRESH', 0, 4, 3, 'DLC', 'SOUSPRODUIT'),
  ('ABATS-BOV', 'Abats de bœuf', 'أحشاء بقر', 'SSPROD', 'BY_PRODUCT', 'KG', FALSE, 1, NULL, 'FRESH', 0, 4, 3, 'DLC', 'SOUSPRODUIT'),
  ('PP-1KG', 'Petits pois surgelés 1 kg', 'جلبانة مجمدة', 'LEGUMES', 'FINISHED', 'PCE', FALSE, 1, NULL, 'FROZEN', -25, -18, 540, 'DDM', 'PRODUIT'),
  ('HV-1KG', 'Haricots verts surgelés 1 kg', 'لوبيا خضراء مجمدة', 'LEGUMES', 'FINISHED', 'PCE', FALSE, 1, NULL, 'FROZEN', -25, -18, 540, 'DDM', 'PRODUIT'),
  ('POIV-1KG', 'Poivrons surgelés 1 kg', 'فلفل مجمد', 'LEGUMES', 'FINISHED', 'PCE', FALSE, 1, NULL, 'FROZEN', -25, -18, 540, 'DDM', 'PRODUIT'),
  ('MIX-1KG', 'Mélange de légumes surgelés 1 kg', 'خضر مشكلة مجمدة', 'LEGUMES', 'FINISHED', 'PCE', FALSE, 1, NULL, 'FROZEN', -25, -18, 540, 'DDM', 'PRODUIT'),
  ('CRT-5KG', 'Carton viande 5 kg', 'كرتون 5 كغ', 'EMBALLAGE', 'PACKAGING', 'PCE', FALSE, 0.3, NULL, 'DRY', NULL, NULL, NULL, NULL, 'EMBALLAGE'),
  ('SAC-SV', 'Sac sous vide', 'كيس تفريغ', 'EMBALLAGE', 'PACKAGING', 'PCE', FALSE, 0.02, NULL, 'DRY', NULL, NULL, NULL, NULL, 'EMBALLAGE')
) AS i(code, name_fr, name_ar, fam, typ, uom, cw, nw, tol, stor, tmin, tmax, life, lt, cat);

-- Partners (fictitious identifiers; RIB keys computed modulo 97) -------------------------------------
INSERT INTO masterdata.partner (id, company_id, code, legal_name, legal_form, roles, rc, nif, nis, currency,
                                payment_terms_days, credit_limit, price_group, sales_rep, status, validated_by,
                                validated_at, created_at, created_by, updated_at, updated_by) VALUES
 ('50000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'C-GROS-001',
  'Grossiste Viandes du Centre (démo)', 'SARL', 'CUSTOMER', '16/00-1000001B19', '000016100000001',
  '000016100000001', 'DZD', 30, 5000000, 'GROS', 'commercial', 'ACTIVE', 'ku-finance', now(), now(), 'seed', now(), 'seed'),
 ('50000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'C-REST-001',
  'Restaurant Les Oliviers (démo)', 'EURL', 'CUSTOMER', '16/00-1000002B19', '000016100000002',
  '000016100000002', 'DZD', 15, 800000, 'RESTO', 'commercial', 'ACTIVE', 'ku-finance', now(), now(), 'seed', now(), 'seed'),
 ('50000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001', 'C-INST-001',
  'Cantine institutionnelle (démo)', 'EPE', 'CUSTOMER', '16/00-1000003B19', '000016100000003',
  '000016100000003', 'DZD', 60, 12000000, 'INSTIT', 'commercial', 'ACTIVE', 'ku-finance', now(), now(), 'seed', now(), 'seed'),
 ('50000000-0000-0000-0000-000000000011', '10000000-0000-0000-0000-000000000001', 'F-EMB-001',
  'Emballages Sahel (démo)', 'SARL', 'SUPPLIER', '35/00-2000001B18', '000035200000001',
  '000035200000001', 'DZD', 60, NULL, NULL, NULL, 'ACTIVE', 'ku-finance', now(), now(), 'seed', now(), 'seed'),
 ('50000000-0000-0000-0000-000000000012', '10000000-0000-0000-0000-000000000001', 'F-TRANS-001',
  'Transit Port d''Alger (démo)', 'SPA', 'SUPPLIER,PROVIDER', '16/00-2000002B17', '000016200000002',
  '000016200000002', 'DZD', 30, NULL, NULL, NULL, 'ACTIVE', 'ku-finance', now(), now(), 'seed', now(), 'seed'),
 ('50000000-0000-0000-0000-000000000021', '10000000-0000-0000-0000-000000000001', 'E-ALI-001',
  'Éleveur Ali B. (démo)', 'PERSON', 'BREEDER,SUPPLIER', NULL, NULL, NULL, 'DZD', 15, NULL, NULL, NULL,
  'ACTIVE', 'ku-finance', now(), now(), 'seed', now(), 'seed');

INSERT INTO masterdata.partner_address (id, partner_id, kind, line1, wilaya, commune, country) VALUES
 (gen_random_uuid(), '50000000-0000-0000-0000-000000000001', 'BILLING', 'Zone industrielle (démo)', 'Blida', 'Boufarik', 'DZ'),
 (gen_random_uuid(), '50000000-0000-0000-0000-000000000002', 'BILLING', 'Rue des Oliviers (démo)', 'Alger', 'Hydra', 'DZ'),
 (gen_random_uuid(), '50000000-0000-0000-0000-000000000011', 'BILLING', 'Zone d''activité (démo)', 'Boumerdès', 'Corso', 'DZ');

-- Demo approval circuit for purchase requisitions (thresholds in DZD, parameterisable)
INSERT INTO platform.workflow_definition (id, company_id, document_type, name, active,
                                          created_at, created_by, updated_at, updated_by)
VALUES ('60000000-0000-0000-0000-000000000001', NULL, 'PURCHASE_REQUISITION', 'Approbation des demandes d''achat',
        TRUE, now(), 'seed', now(), 'seed');
INSERT INTO platform.workflow_step (id, definition_id, sequence_no, name, approver_role, min_amount, max_amount,
                                    escalation_hours, escalation_role) VALUES
 (gen_random_uuid(), '60000000-0000-0000-0000-000000000001', 1, 'Responsable (N+1)', 'MANAGEMENT_CONTROLLER', NULL, NULL, 24, 'EXECUTIVE'),
 (gen_random_uuid(), '60000000-0000-0000-0000-000000000001', 2, 'DFC', 'KEY_USER_FINANCE', 500000, NULL, 48, 'EXECUTIVE'),
 (gen_random_uuid(), '60000000-0000-0000-0000-000000000001', 3, 'Direction générale', 'EXECUTIVE', 2000000, NULL, 72, NULL);
