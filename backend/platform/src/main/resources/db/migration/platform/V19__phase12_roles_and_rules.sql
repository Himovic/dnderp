-- Phase 12 duties. Contractor contracts (MAI-122) and planned stops (MAI-123): the maintenance manager prepares contracts and
-- requests stops; the maintenance key user (GMAO administrator) validates contracts; production approves the stops of
-- its equipment. Editable in the role screens.
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('MAINTENANCE_MANAGER', 'maintenance:contract:create'),
  ('MAINTENANCE_MANAGER', 'maintenance:contract:update'),
  ('MAINTENANCE_MANAGER', 'maintenance:contract:read'),
  ('MAINTENANCE_MANAGER', 'maintenance:stop:create'),
  ('MAINTENANCE_MANAGER', 'maintenance:stop:update'),
  ('MAINTENANCE_MANAGER', 'maintenance:stop:read'),
  ('MAINTENANCE_TECHNICIAN', 'maintenance:contract:read'),
  ('KEY_USER_MAINTENANCE', 'maintenance:contract:validate'),
  ('KEY_USER_MAINTENANCE', 'maintenance:contract:read'),
  ('KEY_USER_MAINTENANCE', 'maintenance:stop:read'),
  ('PRODUCTION_LEAD', 'maintenance:stop:validate'),
  ('PRODUCTION_LEAD', 'maintenance:stop:read'),
  ('PRODUCTION_PLANNER', 'maintenance:stop:read')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('MNT_CONTRACT_APPROVAL', 'MNT', 'Le rédacteur d''un contrat prestataire ne le valide pas.'),
  ('MNT_STOP_APPROVAL', 'MNT', 'Le demandeur d''un arrêt programmé ne l''approuve pas (approbation par la production).')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);

-- Accounting attaches the supporting documents of its entries (journals requiring evidence, FIN-008) and reads them.
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('ACCOUNTANT', 'platform:dms:create'),
  ('ACCOUNTANT', 'platform:dms:read'),
  ('ACCOUNTANT', 'platform:dms:update'),
  ('KEY_USER_FINANCE', 'platform:dms:read')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);
