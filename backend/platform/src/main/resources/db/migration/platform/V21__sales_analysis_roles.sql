-- Phase 12: sales analysis (EXT-0133..0135). The sales key user and the sales reps save and run analyses; the
-- management controller and the finance key user freeze a reconciled analysis (another user than the one who ran it).
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('KEY_USER_SALES', 'sales:analysis:create'),
  ('KEY_USER_SALES', 'sales:analysis:read'),
  ('KEY_USER_SALES', 'sales:analysis:validate'),
  ('SALES_REP', 'sales:analysis:read'),
  ('MANAGEMENT_CONTROLLER', 'sales:analysis:read'),
  ('MANAGEMENT_CONTROLLER', 'sales:analysis:validate'),
  ('KEY_USER_FINANCE', 'sales:analysis:validate'),
  ('EXECUTIVE', 'sales:analysis:read')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('SAL_ANALYSIS_FREEZE', 'O2C', 'L''auteur d''une analyse des ventes ne la fige pas.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
