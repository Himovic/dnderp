-- Phase 6 demo data (fictitious): cutting room, validated cutting BOM of a bovine carcass (cuts, bones, waste),
-- mincing work centre, livestock pen.
INSERT INTO production.workcenter (id, company_id, code, name, hours_per_day, cost_per_hour) VALUES
 ('63000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'DECOUPE-1', 'Salle de découpe 1', 8, 2500),
 ('63000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'HACHOIR', 'Hachoir et conditionnement', 8, 1800);

INSERT INTO production.bom (id, company_id, code, name, kind, item_id, base_qty, version, status, created_by, created_at,
                            validated_by, validated_at)
SELECT '64000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'DEC-CARC-BOV',
       'Découpe carcasse bovine', 'DISASSEMBLY', i.id, 1, 1, 'ACTIVE', 'ku-production', now(), 'cdg', now()
FROM masterdata.item i WHERE i.code = 'CARC-BOV' AND i.company_id = '10000000-0000-0000-0000-000000000001';

INSERT INTO production.bom_line (id, bom_id, item_id, role, qty_per_base, weight_ratio, cost_share, critical)
SELECT gen_random_uuid(), '64000000-0000-0000-0000-000000000001', i.id, l.role, l.qty, l.ratio, l.share, TRUE
FROM (VALUES ('CARC-BOV', 'INPUT', 1.0, NULL::numeric, NULL::numeric),
             ('FF-BOV', 'OUTPUT', 39.0, 0.70, 0.85),
             ('OS-BOV', 'BYPRODUCT', 56.0, 0.20, 0.15)) AS l(code, role, qty, ratio, share)
JOIN masterdata.item i ON i.code = l.code AND i.company_id = '10000000-0000-0000-0000-000000000001';
INSERT INTO production.bom_line (id, bom_id, item_id, role, qty_per_base, weight_ratio, cost_share, critical)
VALUES (gen_random_uuid(), '64000000-0000-0000-0000-000000000001', NULL, 'WASTE', 0, 0.10, 0, FALSE);

INSERT INTO production.bom_operation (id, bom_id, seq, name, workcenter_id, minutes_per_base)
VALUES (gen_random_uuid(), '64000000-0000-0000-0000-000000000001', 10, 'Découpe et parage',
        '63000000-0000-0000-0000-000000000001', 120);

INSERT INTO livestock.pen (id, company_id, code, name, capacity)
VALUES ('65000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'PARC-1',
        'Parc d''attente bovins', 60);
