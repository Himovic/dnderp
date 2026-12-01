-- Phase 7 demo data (fictitious): calibrated instruments, a generic release control plan, a HACCP CCP of the cutting
-- room, a temperature sensor covering cold room CF02 and a calibrated floor scale.
INSERT INTO quality.instrument (id, company_id, code, name, calibrated_on, calibration_days, created_by, created_at)
VALUES
 ('70000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'SONDE-01',
  'Sonde de température à cœur', current_date, 365, 'ku-qualite', now()),
 ('70000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'PH-01', 'pH-mètre laboratoire',
  current_date, 180, 'ku-qualite', now());

INSERT INTO quality.control_plan (id, company_id, code, version, name, item_id, trigger_kind, sample_size, status,
                                  created_by, created_at, validated_by, validated_at)
VALUES ('71000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'PC-LIB-01', 1,
        'Contrôle libératoire viandes fraîches', NULL, 'STORAGE', 2, 'ACTIVE', 'ku-qualite', now(), 'resp-qualite',
        now());

INSERT INTO quality.plan_characteristic (id, plan_id, seq, name, kind, unit, min_value, max_value, method,
                                         instrument_required, reagent_required, critical) VALUES
 (gen_random_uuid(), '71000000-0000-0000-0000-000000000001', 10, 'Température à cœur', 'MEASURE', '°C', -1, 4,
  'Sonde piquée au cœur', TRUE, FALSE, TRUE),
 (gen_random_uuid(), '71000000-0000-0000-0000-000000000001', 20, 'pH', 'MEASURE', NULL, 5.4, 6.2, 'pH-mètre',
  TRUE, TRUE, TRUE),
 (gen_random_uuid(), '71000000-0000-0000-0000-000000000001', 30, 'Aspect et odeur', 'ATTRIBUTE', NULL, NULL, NULL,
  'Examen visuel et olfactif', FALSE, FALSE, TRUE);

INSERT INTO quality.haccp_ccp (id, company_id, code, step, hazard, parameter, unit, limit_min, limit_max,
                               frequency_minutes, corrective_action, status, created_by, created_at, validated_by,
                               validated_at)
VALUES ('72000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'CCP-DEC-01',
        'Découpe — ambiance de la salle', 'Multiplication bactérienne (Listeria, Salmonella)', 'Température ambiante',
        '°C', NULL, 12, 60, 'Arrêter la découpe, remettre les pièces en chambre froide, prévenir la maintenance',
        'ACTIVE', 'ku-qualite', now(), 'resp-qualite', now());

INSERT INTO coldchain.sensor (id, company_id, code, name, kind, min_temp, max_temp, interval_minutes, created_by,
                              created_at)
VALUES ('73000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'TS-CF02',
        'Chambre froide 2 — sonde ambiance', 'ROOM', 0, 4, 15, 'ku-qualite', now());

INSERT INTO coldchain.sensor_location (sensor_id, location_id)
SELECT '73000000-0000-0000-0000-000000000001', l.id
FROM masterdata.location l JOIN masterdata.storage_zone z ON z.id = l.zone_id
WHERE z.id = '21000000-0000-0000-0000-000000000002';

INSERT INTO production.scale (id, company_id, code, name, workcenter_id, capacity_kg, calibrated_on, calibration_days,
                              created_by, created_at)
VALUES ('74000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'BAL-SOL-1',
        'Balance au sol — salle de découpe', '63000000-0000-0000-0000-000000000001', 1500, current_date, 365,
        'ku-production', now());
