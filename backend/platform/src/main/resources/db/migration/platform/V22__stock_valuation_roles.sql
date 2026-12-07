-- Phase 12: stock valuation and expiry history (EXT-0169..0174). Management control requests revaluations and runs
-- valuations; another controller or the finance key user validates them; revaluations above the variance threshold
-- are reserved to the Direction (inventory:valuation:admin), which management control no longer holds through a
-- wildcard. Expiry corrections are requested and validated by two distinct quality users. Editable in the role screens.
DELETE FROM role_permission WHERE pattern = 'inventory:valuation:*'
  AND role_id = (SELECT id FROM app_role WHERE code = 'MANAGEMENT_CONTROLLER');

INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('MANAGEMENT_CONTROLLER', 'inventory:valuation:create'),
  ('MANAGEMENT_CONTROLLER', 'inventory:valuation:read'),
  ('MANAGEMENT_CONTROLLER', 'inventory:valuation:update'),
  ('MANAGEMENT_CONTROLLER', 'inventory:valuation:validate'),
  ('KEY_USER_FINANCE', 'inventory:valuation:validate'),
  ('KEY_USER_INVENTORY', 'inventory:valuation:read'),
  ('EXECUTIVE', 'inventory:valuation:admin')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('INV_REVALUATION', 'STK', 'Le demandeur d''une réévaluation du coût moyen ne la valide pas.'),
  ('INV_VALUATION_VALIDATION', 'STK', 'L''auteur d''une valorisation du stock ne la valide pas.'),
  ('INV_EXPIRY_CHANGE', 'Q2R', 'Le demandeur d''une correction de date de péremption ne la valide pas.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
