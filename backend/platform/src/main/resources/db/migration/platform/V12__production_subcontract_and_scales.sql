-- Phase 6 completion: subcontracting orders are created by the planner; scales are declared by the production key
-- user, their calibration is recorded by quality (Q2R PCI 0) and readings are taken at the workshop and the store.
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('PRODUCTION_PLANNER', 'production:subcontract:create'),
  ('KEY_USER_PRODUCTION', 'production:scale:admin'),
  ('QUALITY_MANAGER', 'production:scale:validate'),
  ('QUALITY_MANAGER', 'production:scale:read'),
  ('KEY_USER_QUALITY', 'production:scale:validate'),
  ('KEY_USER_QUALITY', 'production:scale:read'),
  ('PRODUCTION_LEAD', 'production:scale:create'),
  ('PRODUCTION_LEAD', 'production:scale:read'),
  ('STOREKEEPER', 'production:scale:create'),
  ('STOREKEEPER', 'production:scale:read')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);
