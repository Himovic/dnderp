-- Phase 8 duties (maintenance). The maintenance manager converts requests, validates permits and contractor reports;
-- technicians diagnose and execute but have no store self-service (spare parts issued by the storekeeper against a
-- work order, PCI 3); acceptance belongs to production (PCI 5); the maintenance key user (GMAO administrator) closes
-- the valuation (PCI 6); management control analyses costs, MTBF and MTTR (PCI 7). Editable in the role screens.
INSERT INTO app_role (id, code, label_fr, label_ar, label_en, system_role, mfa_required, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'MAINTENANCE_MANAGER', 'Responsable maintenance', 'مسؤول الصيانة', 'Maintenance manager', TRUE, FALSE, now(), 'system', now(), 'system'
WHERE NOT EXISTS (SELECT 1 FROM app_role WHERE code = 'MAINTENANCE_MANAGER');

INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('MAINTENANCE_MANAGER', 'maintenance:workorder:*'),
  ('MAINTENANCE_MANAGER', 'maintenance:request:*'),
  ('MAINTENANCE_MANAGER', 'maintenance:diagnosis:*'),
  ('MAINTENANCE_MANAGER', 'maintenance:permit:*'),
  ('MAINTENANCE_MANAGER', 'maintenance:contractorreport:validate'),
  ('MAINTENANCE_MANAGER', 'maintenance:plan:*'),
  ('MAINTENANCE_MANAGER', 'maintenance:equipment:*'),
  ('MAINTENANCE_MANAGER', 'maintenance:counter:*'),
  ('MAINTENANCE_MANAGER', 'maintenance:sparepart:*'),
  ('MAINTENANCE_MANAGER', 'maintenance:costing:read'),
  ('MAINTENANCE_MANAGER', 'maintenance:*:read'),
  ('MAINTENANCE_MANAGER', 'inventory:*:read'),
  ('MAINTENANCE_MANAGER', 'purchasing:requisition:read'),
  ('MAINTENANCE_MANAGER', 'masterdata:*:read'),
  ('MAINTENANCE_TECHNICIAN', 'maintenance:counter:create'),
  ('MAINTENANCE_TECHNICIAN', 'maintenance:contractorreport:create'),
  ('MAINTENANCE_TECHNICIAN', 'inventory:*:read'),
  ('KEY_USER_MAINTENANCE', 'maintenance:plan:*'),
  ('KEY_USER_MAINTENANCE', 'maintenance:sparepart:*'),
  ('KEY_USER_MAINTENANCE', 'maintenance:closing:validate'),
  ('KEY_USER_MAINTENANCE', 'maintenance:counter:*'),
  ('STOREKEEPER', 'maintenance:issue:create'),
  ('STOREKEEPER', 'maintenance:workorder:read'),
  ('STOREKEEPER', 'maintenance:request:create'),
  ('WAREHOUSE_TEAM_LEAD', 'maintenance:request:create'),
  ('PRODUCTION_LEAD', 'maintenance:acceptance:validate'),
  ('PRODUCTION_LEAD', 'maintenance:request:create'),
  ('PRODUCTION_LEAD', 'maintenance:workorder:read'),
  ('PRODUCTION_LEAD', 'maintenance:equipment:read'),
  ('PRODUCTION_LEAD', 'maintenance:request:read'),
  ('EXECUTIVE', 'maintenance:*:read'),
  ('QUALITY_MANAGER', 'maintenance:request:create')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('MNT_ACCEPTANCE', 'MNT', 'La recette de remise en service n''est pas faite par un exécutant de l''OT.'),
  ('MNT_CLOSING', 'MNT', 'L''exécutant d''un OT ne clôture pas sa valorisation.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
