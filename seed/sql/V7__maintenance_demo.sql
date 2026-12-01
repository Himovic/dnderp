-- Phase 8 demo data (fictitious): equipment tree of the cutting line, a cold-room compressor, an hour counter,
-- preventive plans (calendar with a spare part, counter every 500 h) and a spare part with its reorder point.
INSERT INTO masterdata.item (id, company_id, code, name_fr, name_ar, family_id, item_type, stock_uom, sales_uom,
                             weight_uom, catch_weight, nominal_weight, weight_tolerance_pct, storage_condition,
                             temp_min, temp_max, shelf_life_days, shelf_life_type, lot_managed, picking_policy,
                             vat_code, account_category, status, submitted_by, validated_by, validated_at,
                             created_at, created_by, updated_at, updated_by)
VALUES ('40000000-0000-0000-0000-000000000090', '10000000-0000-0000-0000-000000000001', 'PDR-LAME',
        'Lame de scie à ruban 3 m', 'شفرة منشار شريطي', NULL, 'SPARE_PART', 'PCE', 'PCE', 'KG', FALSE, NULL, NULL,
        'DRY', NULL, NULL, NULL, NULL, FALSE, 'FIFO', 'TVA19', 'MATIERE', 'ACTIVE', 'seed', 'ku-stocks', now(), now(),
        'seed', now(), 'seed');

INSERT INTO maintenance.equipment (id, company_id, code, name, parent_id, kind, criticality, cost_center,
                                   serial_number, commissioned_on, permit_required, created_by, created_at) VALUES
 ('80000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'USINE-BMD', 'Usine de Boumerdès',
  NULL, 'SITE', 'C', 'ADM', NULL, NULL, FALSE, 'ku-maintenance', now()),
 ('80000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'LIGNE-DEC', 'Ligne de découpe',
  '80000000-0000-0000-0000-000000000001', 'LINE', 'B', 'ADM', NULL, NULL, FALSE, 'ku-maintenance', now()),
 ('80000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001', 'SCIE-01', 'Scie à ruban 01',
  '80000000-0000-0000-0000-000000000002', 'EQUIPMENT', 'A', 'ADM', 'SR-2019-0451', DATE '2019-03-15', TRUE,
  'ku-maintenance', now()),
 ('80000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000001', 'SCIE-01-MOT', 'Moteur de la scie 01',
  '80000000-0000-0000-0000-000000000003', 'COMPONENT', 'A', 'ADM', NULL, DATE '2019-03-15', TRUE, 'ku-maintenance',
  now()),
 ('80000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000001', 'COMP-CF02',
  'Compresseur chambre froide 2', '80000000-0000-0000-0000-000000000001', 'EQUIPMENT', 'B', 'ADM', 'CP-2021-118',
  DATE '2021-06-01', FALSE, 'ku-maintenance', now());

INSERT INTO maintenance.counter (id, equipment_id, code, unit, last_value, last_read_at)
VALUES ('81000000-0000-0000-0000-000000000001', '80000000-0000-0000-0000-000000000003', 'H', 'h', 0, now());

INSERT INTO maintenance.preventive_plan (id, company_id, code, name, equipment_id, trigger_kind, interval_days,
                                         counter_id, interval_value, next_due_date, next_due_value, estimated_hours,
                                         operations, created_by, created_at) VALUES
 ('82000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'PM-GRAISSAGE',
  'Graissage et changement de lame', '80000000-0000-0000-0000-000000000003', 'CALENDAR', 30, NULL, NULL,
  current_date + 3, NULL, 2, 'Graisser les paliers, remplacer la lame, contrôler la tension et les carters',
  'ku-maintenance', now()),
 ('82000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'PM-REV500',
  'Révision moteur toutes les 500 h', '80000000-0000-0000-0000-000000000003', 'COUNTER', NULL,
  '81000000-0000-0000-0000-000000000001', 500, NULL, 500, 4,
  'Contrôle roulements, alignement poulies, nettoyage du moteur', 'ku-maintenance', now());

INSERT INTO maintenance.plan_part (plan_id, item_id, qty)
VALUES ('82000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000090', 1);

INSERT INTO maintenance.spare_part (company_id, item_id, reorder_point, reorder_qty, cost_center)
VALUES ('10000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000090', 3, 10, 'ADM');
