-- Phase 6 duties (production, planning, livestock). The workshop lead launches orders and declares production
-- (PCI 2/4), cannot change BOMs (SOD_P2PR_4) nor release lots (SOD_P2PR_5); BOMs are validated by management
-- control; MRP is validated by the planner only (PCI 0). Editable in the role screens.
INSERT INTO app_role (id, code, label_fr, label_ar, label_en, system_role, mfa_required, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'PRODUCTION_LEAD', 'Chef d''atelier', 'رئيس الورشة', 'Workshop lead', TRUE, FALSE, now(), 'system', now(), 'system'
WHERE NOT EXISTS (SELECT 1 FROM app_role WHERE code = 'PRODUCTION_LEAD');

INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('PRODUCTION_LEAD', 'production:order:release'),
  ('PRODUCTION_LEAD', 'production:order:update'),
  ('PRODUCTION_LEAD', 'production:declaration:*'),
  ('PRODUCTION_LEAD', 'production:order:read'),
  ('PRODUCTION_LEAD', 'production:bom:read'),
  ('PRODUCTION_LEAD', 'production:routing:read'),
  ('PRODUCTION_LEAD', 'livestock:animal:*'),
  ('PRODUCTION_LEAD', 'livestock:slaughter:*'),
  ('PRODUCTION_LEAD', 'inventory:*:read'),
  ('PRODUCTION_LEAD', 'masterdata:*:read'),
  ('STOREKEEPER', 'production:consumption:create'),
  ('STOREKEEPER', 'production:order:read'),
  ('MANAGEMENT_CONTROLLER', 'production:bom:validate'),
  ('KEY_USER_PRODUCTION', 'livestock:config:admin'),
  ('KEY_USER_PRODUCTION', 'masterdata:*:read'),
  ('PRODUCTION_PLANNER', 'masterdata:*:read'),
  ('SALES_REP', 'planning:forecast:create'),
  ('SALES_REP', 'planning:forecast:update'),
  ('SALES_REP', 'planning:forecast:read'),
  ('BUYER', 'livestock:purchase:*'),
  ('BUYER', 'livestock:animal:read'),
  ('QUALITY_MANAGER', 'livestock:inspection:*'),
  ('QUALITY_MANAGER', 'livestock:animal:read'),
  ('KEY_USER_SALES', 'livestock:sale:*'),
  ('KEY_USER_SALES', 'livestock:animal:read')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('P2PR_ORDER_LAUNCH', 'P2PR', 'Le créateur d''un OF ne le lance pas en fabrication.'),
  ('P2PR_BOM_APPROVAL', 'P2PR', 'Le rédacteur d''une nomenclature ne la valide pas.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
