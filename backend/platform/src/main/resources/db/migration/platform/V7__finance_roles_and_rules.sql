-- Finance duties (ADR 0009). Treasury: a TREASURER role prepares (accounts, statements, reconciliation,
-- payment proposals, execution) and the signatories (EXECUTIVE, KEY_USER_FINANCE) sign.
-- All of it remains editable in the role administration screens.
INSERT INTO app_role (id, code, label_fr, label_ar, label_en, system_role, mfa_required, created_at, created_by, updated_at, updated_by) VALUES
  (gen_random_uuid(), 'TREASURER', 'Trésorier', 'أمين الخزينة', 'Treasurer', TRUE, TRUE, now(), 'system', now(), 'system');

INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('TREASURER', 'treasury:account:*'),
  ('TREASURER', 'treasury:statement:*'),
  ('TREASURER', 'treasury:reconciliation:*'),
  ('TREASURER', 'treasury:payment:create'),
  ('TREASURER', 'treasury:payment:update'),
  ('TREASURER', 'treasury:payment:read'),
  ('TREASURER', 'treasury:instrument:*'),
  ('TREASURER', 'treasury:forecast:*'),
  ('TREASURER', 'treasury:cash:*'),
  ('TREASURER', 'treasury:mandate:read'),
  ('TREASURER', 'finance:*:read'),
  ('TREASURER', 'masterdata:partner:read'),
  ('TREASURER', 'masterdata:bankaccount:read'),
  ('EXECUTIVE', 'treasury:payment:validate'),
  ('KEY_USER_FINANCE', 'treasury:payment:validate'),
  ('KEY_USER_FINANCE', 'treasury:mandate:*'),
  ('MANAGEMENT_CONTROLLER', 'consolidation:*:*'),
  ('EXECUTIVE', 'budget:override:validate'),
  ('EXECUTIVE', 'assets:disposal:validate')
) AS p(code, pattern) ON p.code = r.code;

INSERT INTO sod_execution_rule (code, process, description) VALUES
  ('TRS_RIB_ENTRY_SIGNATURE', 'P2P', 'Le saisisseur d''un RIB ne signe pas un ordre de virement qui le contient.'),
  ('TRS_MANDATE_SELF_GRANT', 'P2P', 'Un utilisateur ne s''attribue pas lui-même un pouvoir de signature.'),
  ('ASSET_VALIDATION', 'FIN', 'Le créateur d''une fiche d''immobilisation ne la met pas en service.'),
  ('ASSET_DISPOSAL', 'FIN', 'La sortie d''une immobilisation est validée par un autre utilisateur que le demandeur.'),
  ('BUDGET_VALIDATION', 'FIN', 'Le préparateur d''une version budgétaire ne la valide pas.'),
  ('BUDGET_OVERRIDE', 'FIN', 'Le demandeur d''un dépassement budgétaire ne l''autorise pas.');

-- Treasurer prepares, never signs; the person who executes was not a signatory.
INSERT INTO sod_rule (id, code, process, description, permission_a, permission_b, severity, created_at, created_by, updated_at, updated_by) VALUES
  (gen_random_uuid(), 'SOD_TRS_1', 'P2P', 'Le préparateur des virements ne les signe pas.', 'treasury:payment:create', 'treasury:payment:validate', 'BLOCK', now(), 'system', now(), 'system');
