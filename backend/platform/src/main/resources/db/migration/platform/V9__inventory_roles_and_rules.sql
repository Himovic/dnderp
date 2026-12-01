-- Phase 4 duties (inventory, warehouse). Q2R PCI 2/3: the quality status of a lot belongs to quality
-- (logistics has no right on it); release needs two quality validators. Editable in the role screens.
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('QUALITY_MANAGER', 'inventory:lot:*'),
  ('KEY_USER_QUALITY', 'inventory:lot:*'),
  ('KEY_USER_QUALITY', 'inventory:*:read'),
  ('EXECUTIVE', 'inventory:scrap:*'),
  ('STOREKEEPER', 'inventory:scrap:create'),
  ('WAREHOUSE_TEAM_LEAD', 'inventory:scrap:create'),
  ('QUALITY_MANAGER', 'inventory:scrap:create'),
  ('MANAGEMENT_CONTROLLER', 'inventory:count:create'),
  ('MANAGEMENT_CONTROLLER', 'inventory:count:update'),
  ('EXECUTIVE', 'inventory:*:read'),
  ('KEY_USER_INVENTORY', 'inventory:movement:*'),
  ('KEY_USER_INVENTORY', 'inventory:transfer:*'),
  ('KEY_USER_INVENTORY', 'inventory:count:*'),
  ('KEY_USER_INVENTORY', 'inventory:reservation:*'),
  ('KEY_USER_INVENTORY', 'warehouse:*:read'),
  ('KEY_USER_WAREHOUSE', 'inventory:*:read'),
  ('KEY_USER_WAREHOUSE', 'warehouse:*:*'),
  ('EXECUTIVE', 'inventory:adjustment:*'),
  ('MANAGEMENT_CONTROLLER', 'inventory:valuation:*'),
  ('KEY_USER_FINANCE', 'inventory:valuation:read'),
  ('ACCOUNTANT', 'inventory:valuation:read'),
  ('STOREKEEPER', 'inventory:reservation:read'),
  ('WAREHOUSE_TEAM_LEAD', 'inventory:transfer:*'),
  ('WAREHOUSE_TEAM_LEAD', 'warehouse:shipping:validate')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('INV_TRANSFER_RECEIPT', 'INV', 'L''expéditeur d''un transfert inter-sites n''en valide pas la réception.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
