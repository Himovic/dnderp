-- Phase 11 assistant: management control asks for KPI forecasts and anomaly analyses and decides them (a forecast
-- accepted becomes a KPI target change request validated by another user); accountants and the finance key user have
-- supplier invoices read by the assistant. Proposals are never applied without a decision. Editable in the role screens.
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('MANAGEMENT_CONTROLLER', 'ai:suggestion:read'),
  ('MANAGEMENT_CONTROLLER', 'ai:suggestion:create'),
  ('MANAGEMENT_CONTROLLER', 'ai:suggestion:validate'),
  ('KEY_USER_FINANCE', 'ai:suggestion:read'),
  ('KEY_USER_FINANCE', 'ai:suggestion:create'),
  ('KEY_USER_FINANCE', 'ai:suggestion:validate'),
  ('ACCOUNTANT', 'ai:suggestion:read'),
  ('ACCOUNTANT', 'ai:suggestion:create'),
  ('ACCOUNTANT', 'ai:suggestion:validate')
) AS p(role, pattern) ON p.role = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission x WHERE x.role_id = r.id AND x.pattern = p.pattern);
