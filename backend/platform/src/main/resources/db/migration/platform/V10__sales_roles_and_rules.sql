-- Phase 5 duties (O2C, CRM, logistics, points of sale, customer portal). Editable in the role screens.
-- External role of the customer portal: no internal permission; the portal module resolves the customer
-- linked to the account and filters every call (same principle as the supplier portal, ADR 0011).
INSERT INTO app_role (id, code, label_fr, label_ar, label_en, system_role, mfa_required, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'CUSTOMER_PORTAL', 'Client (portail)', 'زبون (البوابة)', 'Customer (portal)', TRUE, FALSE, now(), 'system', now(), 'system'
WHERE NOT EXISTS (SELECT 1 FROM app_role WHERE code = 'CUSTOMER_PORTAL');

-- Least privilege: the warehouse team lead plans and runs trips but does not acknowledge cold-chain excursions
-- (quality decision), which the phase 0 wildcard allowed.
DELETE FROM role_permission WHERE pattern = 'logistics:*:*'
  AND role_id = (SELECT id FROM app_role WHERE code = 'WAREHOUSE_TEAM_LEAD');

INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('KEY_USER_SALES', 'sales:pricelist:*'),
  ('KEY_USER_SALES', 'sales:discount:validate'),
  ('KEY_USER_SALES', 'customerportal:account:*'),
  ('KEY_USER_SALES', 'pos:session:validate'),
  ('KEY_USER_SALES', 'pos:register:*'),
  ('EXECUTIVE', 'sales:pricelist:validate'),
  ('EXECUTIVE', 'sales:discount:validate'),
  ('SALES_REP', 'sales:delivery:read'),
  ('SALES_REP', 'pos:ticket:*'),
  ('SALES_REP', 'pos:session:create'),
  ('SALES_REP', 'pos:session:update'),
  ('SALES_REP', 'pos:*:read'),
  ('KEY_USER_FINANCE', 'sales:credit:validate'),
  ('KEY_USER_FINANCE', 'sales:creditnote:validate'),
  ('KEY_USER_FINANCE', 'sales:*:read'),
  ('ACCOUNTANT', 'sales:invoice:create'),
  ('ACCOUNTANT', 'sales:creditnote:create'),
  ('ACCOUNTANT', 'sales:collection:update'),
  ('ACCOUNTANT', 'pos:*:read'),
  ('TREASURER', 'treasury:receipt:*'),
  ('TREASURER', 'sales:*:read'),
  ('STOREKEEPER', 'logistics:delivery:*'),
  ('STOREKEEPER', 'logistics:trip:read'),
  ('STOREKEEPER', 'sales:delivery:read'),
  ('STOREKEEPER', 'platform:dms:create'),
  ('WAREHOUSE_TEAM_LEAD', 'logistics:trip:create'),
  ('WAREHOUSE_TEAM_LEAD', 'logistics:trip:update'),
  ('WAREHOUSE_TEAM_LEAD', 'logistics:trip:read'),
  ('WAREHOUSE_TEAM_LEAD', 'logistics:delivery:*'),
  ('WAREHOUSE_TEAM_LEAD', 'sales:delivery:read'),
  ('WAREHOUSE_TEAM_LEAD', 'platform:dms:create'),
  ('KEY_USER_WAREHOUSE', 'logistics:config:*'),
  ('KEY_USER_WAREHOUSE', 'logistics:trip:create'),
  ('KEY_USER_WAREHOUSE', 'logistics:trip:update'),
  ('KEY_USER_WAREHOUSE', 'logistics:trip:read'),
  ('KEY_USER_WAREHOUSE', 'sales:delivery:read'),
  ('QUALITY_MANAGER', 'logistics:trip:validate'),
  ('QUALITY_MANAGER', 'logistics:trip:read'),
  ('CUSTOMER_PORTAL', 'customerportal:portal:*')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('O2C_PRICELIST_APPROVAL', 'O2C', 'L''auteur d''un tarif ne l''active pas (séparation fixation / saisie des prix).'),
  ('O2C_DISCOUNT_APPROVAL', 'O2C', 'L''agent qui saisit la commande ne valide pas sa remise hors barème.'),
  ('O2C_CREDIT_RELEASE', 'O2C', 'L''agent qui saisit la commande ne la débloque pas pour encours.'),
  ('POS_SESSION_CLOSE', 'O2C', 'Le caissier ne valide pas seul la clôture de sa caisse.'),
  ('CRM_CONVERSION', 'O2C', 'Le commercial qui convertit une opportunité ne valide pas le tiers créé.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
