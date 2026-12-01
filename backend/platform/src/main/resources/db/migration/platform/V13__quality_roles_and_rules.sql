-- Phase 7 duties (quality, HACCP, cold chain). The quality control technician samples, measures and declares
-- non-conformities (Q2R PCI 0); he never grants a derogation nor releases a lot (PCI 1/2). The quality manager
-- validates plans, decides usage and dispositions, CAPA and audits; the financial validation of a scrap needs
-- inventory:valuation:validate (management control) and, above the threshold, inventory:scrap:admin (Direction) —
-- outside the quality wildcards on purpose (PCI 4). Editable in the role screens.
INSERT INTO app_role (id, code, label_fr, label_ar, label_en, system_role, mfa_required, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'QUALITY_TECHNICIAN', 'Technicien contrôle qualité', 'تقني مراقبة الجودة', 'Quality control technician', TRUE, FALSE, now(), 'system', now(), 'system'
WHERE NOT EXISTS (SELECT 1 FROM app_role WHERE code = 'QUALITY_TECHNICIAN');

INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('QUALITY_TECHNICIAN', 'quality:sample:create'),
  ('QUALITY_TECHNICIAN', 'quality:result:create'),
  ('QUALITY_TECHNICIAN', 'quality:inspection:create'),
  ('QUALITY_TECHNICIAN', 'quality:nonconformity:create'),
  ('QUALITY_TECHNICIAN', 'quality:haccp:create'),
  ('QUALITY_TECHNICIAN', 'quality:capa:update'),
  ('QUALITY_TECHNICIAN', 'quality:*:read'),
  ('QUALITY_TECHNICIAN', 'coldchain:*:read'),
  ('QUALITY_TECHNICIAN', 'inventory:*:read'),
  ('QUALITY_TECHNICIAN', 'production:scale:read'),
  ('QUALITY_TECHNICIAN', 'masterdata:*:read'),
  ('QUALITY_TECHNICIAN', 'platform:dms:read'),
  ('QUALITY_TECHNICIAN', 'platform:dms:create'),
  ('QUALITY_MANAGER', 'platform:dms:read'),
  ('QUALITY_MANAGER', 'platform:dms:create'),
  ('KEY_USER_QUALITY', 'platform:dms:read'),
  ('KEY_USER_QUALITY', 'platform:dms:create'),
  ('QUALITY_MANAGER', 'quality:inspection:*'),
  ('QUALITY_MANAGER', 'quality:instrument:*'),
  ('QUALITY_MANAGER', 'quality:haccp:*'),
  ('QUALITY_MANAGER', 'quality:document:*'),
  ('QUALITY_MANAGER', 'quality:plan:create'),
  ('KEY_USER_QUALITY', 'quality:plan:*'),
  ('KEY_USER_QUALITY', 'quality:instrument:*'),
  ('KEY_USER_QUALITY', 'quality:haccp:admin'),
  ('KEY_USER_QUALITY', 'quality:document:create'),
  ('KEY_USER_QUALITY', 'coldchain:sensor:*'),
  ('EXECUTIVE', 'quality:*:read'),
  ('EXECUTIVE', 'coldchain:*:read'),
  ('PRODUCTION_LEAD', 'quality:haccp:create'),
  ('PRODUCTION_LEAD', 'quality:haccp:read'),
  ('WAREHOUSE_TEAM_LEAD', 'coldchain:*:read'),
  ('STOREKEEPER', 'coldchain:reading:create')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('QUA_PLAN_APPROVAL', 'Q2R', 'Le rédacteur d''un plan de contrôle ne le valide pas.'),
  ('Q2R_DEROGATION', 'Q2R', 'L''analyste qui constate un écart n''accorde pas la dérogation.'),
  ('Q2R_CAPA_EFFECTIVENESS', 'Q2R', 'L''exécutant d''une CAPA ne déclare pas son efficacité.'),
  ('HACCP_PLAN_APPROVAL', 'Q2R', 'Le rédacteur d''un CCP ne valide pas ses limites critiques.'),
  ('HACCP_VERIFICATION', 'Q2R', 'L''opérateur qui saisit un relevé HACCP ne le vérifie pas.'),
  ('QUA_DOCUMENT_APPROVAL', 'Q2R', 'Le rédacteur d''un document qualité ne l''approuve pas.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
