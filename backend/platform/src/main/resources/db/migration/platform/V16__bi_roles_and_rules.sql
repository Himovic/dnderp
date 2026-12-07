-- Phase 10 duties (BI). Every manager reads the dashboard of their domain; management control administers the KPIs
-- (thresholds, targets, owners), computes and freezes the monthly history; a parameter change is applied only once
-- validated by the executive or the finance key user (SoD BI_KPI_CHANGE). Exports are a right of their own; the
-- confidential KPIs (payroll) are reserved to the HR / executive / control roles through bi:confidential:admin (not a
-- read action: the *:*:read wildcard of the administrator and the auditor does not grant it). Editable in the role screens.
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('MANAGEMENT_CONTROLLER', 'bi:*:read'),
  ('MANAGEMENT_CONTROLLER', 'bi:kpi:update'),
  ('MANAGEMENT_CONTROLLER', 'bi:snapshot:create'),
  ('MANAGEMENT_CONTROLLER', 'bi:snapshot:validate'),
  ('MANAGEMENT_CONTROLLER', 'bi:alert:update'),
  ('MANAGEMENT_CONTROLLER', 'bi:export:create'),
  ('MANAGEMENT_CONTROLLER', 'bi:dashboard:*'),
  ('EXECUTIVE', 'bi:kpi:validate'),
  ('EXECUTIVE', 'bi:alert:update'),
  ('EXECUTIVE', 'bi:export:create'),
  ('KEY_USER_FINANCE', 'bi:dg:read'),
  ('KEY_USER_FINANCE', 'bi:finance:read'),
  ('KEY_USER_FINANCE', 'bi:kpi:read'),
  ('KEY_USER_FINANCE', 'bi:kpi:validate'),
  ('KEY_USER_FINANCE', 'bi:alert:*'),
  ('KEY_USER_FINANCE', 'bi:export:*'),
  ('TREASURER', 'bi:finance:read'),
  ('ACCOUNTANT', 'bi:finance:read'),
  ('KEY_USER_SALES', 'bi:sales:read'),
  ('KEY_USER_SALES', 'bi:alert:*'),
  ('KEY_USER_SALES', 'bi:export:*'),
  ('SALES_REP', 'bi:sales:read'),
  ('KEY_USER_PURCHASING', 'bi:purchasing:read'),
  ('KEY_USER_PURCHASING', 'bi:alert:*'),
  ('KEY_USER_PURCHASING', 'bi:export:*'),
  ('BUYER', 'bi:purchasing:read'),
  ('KEY_USER_INVENTORY', 'bi:wms:read'),
  ('KEY_USER_INVENTORY', 'bi:alert:*'),
  ('KEY_USER_INVENTORY', 'bi:export:*'),
  ('KEY_USER_WAREHOUSE', 'bi:wms:read'),
  ('KEY_USER_WAREHOUSE', 'bi:alert:*'),
  ('KEY_USER_WAREHOUSE', 'bi:export:*'),
  ('WAREHOUSE_TEAM_LEAD', 'bi:wms:read'),
  ('KEY_USER_PRODUCTION', 'bi:production:read'),
  ('KEY_USER_PRODUCTION', 'bi:alert:*'),
  ('KEY_USER_PRODUCTION', 'bi:export:*'),
  ('PRODUCTION_PLANNER', 'bi:production:read'),
  ('PRODUCTION_LEAD', 'bi:production:read'),
  ('KEY_USER_QUALITY', 'bi:quality:read'),
  ('KEY_USER_QUALITY', 'bi:alert:*'),
  ('KEY_USER_QUALITY', 'bi:export:*'),
  ('QUALITY_MANAGER', 'bi:quality:read'),
  ('QUALITY_MANAGER', 'bi:alert:*'),
  ('QUALITY_MANAGER', 'bi:export:create'),
  ('KEY_USER_MAINTENANCE', 'bi:maintenance:read'),
  ('KEY_USER_MAINTENANCE', 'bi:alert:*'),
  ('KEY_USER_MAINTENANCE', 'bi:export:*'),
  ('MAINTENANCE_MANAGER', 'bi:maintenance:read'),
  ('MAINTENANCE_MANAGER', 'bi:alert:*'),
  ('MAINTENANCE_MANAGER', 'bi:export:create'),
  ('KEY_USER_HR', 'bi:hr:read'),
  ('KEY_USER_HR', 'bi:alert:*'),
  ('HR_MANAGER', 'bi:hr:read'),
  ('HR_MANAGER', 'bi:confidential:admin'),
  ('MANAGEMENT_CONTROLLER', 'bi:confidential:admin'),
  ('EXECUTIVE', 'bi:confidential:admin'),
  ('HR_MANAGER', 'bi:alert:*'),
  ('HR_MANAGER', 'bi:export:create'),
  ('ERP_ADMIN', 'bi:dsi:read'),
  ('ERP_ADMIN', 'bi:feed:read'),
  ('ERP_ADMIN', 'bi:alert:*'),
  ('SECURITY_ADMIN', 'bi:dsi:read'),
  ('SECURITY_ADMIN', 'bi:export:read')
) AS p(role, pattern) ON p.role = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission x WHERE x.role_id = r.id AND x.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('BI_KPI_CHANGE', 'BI', 'Le demandeur d''une modification du paramétrage d''un indicateur ne la valide pas.'))
  AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
