-- Phase 11 duties (interfaces, API clients). The IT administrator declares interfaces and API clients, corrects the
-- content of a rejected message; the security administrator validates interfaces and activates API clients; the
-- business key users replay the corrected messages of their flows (the corrector never replays: SoD INT_PAYLOAD_FIX).
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('SECURITY_ADMIN', 'integration:interface:read'),
  ('SECURITY_ADMIN', 'integration:interface:validate'),
  ('SECURITY_ADMIN', 'integration:apiclient:read'),
  ('SECURITY_ADMIN', 'integration:apiclient:validate'),
  ('SECURITY_ADMIN', 'integration:monitoring:read'),
  ('AUDITOR', 'integration:apiclient:read'),
  ('KEY_USER_FINANCE', 'integration:message:read'),
  ('KEY_USER_FINANCE', 'integration:message:validate'),
  ('KEY_USER_PURCHASING', 'integration:message:read'),
  ('KEY_USER_PURCHASING', 'integration:message:validate'),
  ('KEY_USER_SALES', 'integration:message:read'),
  ('KEY_USER_SALES', 'integration:message:validate'),
  ('KEY_USER_INVENTORY', 'integration:message:read'),
  ('KEY_USER_INVENTORY', 'integration:message:validate'),
  ('KEY_USER_HR', 'integration:message:read'),
  ('KEY_USER_HR', 'integration:message:validate')
) AS p(role, pattern) ON p.role = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission x WHERE x.role_id = r.id AND x.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('INT_INTERFACE_CHANGE', 'DSI', 'L''auteur d''une fiche interface ne la valide pas.'),
  ('INT_PAYLOAD_FIX', 'DSI', 'Le correcteur du contenu d''un message en erreur ne le rejoue pas.'),
  ('INT_API_CLIENT', 'DSI', 'Le créateur d''un client API ne l''active pas.'))
  AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
