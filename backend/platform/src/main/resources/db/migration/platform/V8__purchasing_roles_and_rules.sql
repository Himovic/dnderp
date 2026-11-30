-- External role of the supplier portal: self-service on the supplier's own documents only (the portal
-- module restricts every call to the partner linked to the account; DMS access is write-only).
INSERT INTO app_role (id, code, label_fr, label_ar, label_en, system_role, mfa_required, created_at, created_by, updated_at, updated_by) VALUES
  (gen_random_uuid(), 'SUPPLIER_PORTAL', 'Fournisseur (portail)', 'مورد (البوابة)', 'Supplier (portal)', TRUE, FALSE, now(), 'system', now(), 'system');

-- P2P duties (phase 3): the BAP is a hierarchical visa (finance key user), the storekeeper reads the
-- orders it receives, operational departments raise purchase requisitions. Editable in the role screens.
INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('KEY_USER_FINANCE', 'purchasing:invoice:validate'),
  ('KEY_USER_FINANCE', 'purchasing:invoice:admin'),
  ('KEY_USER_FINANCE', 'purchasing:*:read'),
  ('QUALITY_MANAGER', 'purchasing:order:read'),
  ('STOREKEEPER', 'purchasing:order:read'),
  ('STOREKEEPER', 'purchasing:receipt:read'),
  ('QUALITY_MANAGER', 'purchasing:receipt:validate'),
  ('QUALITY_MANAGER', 'purchasing:receipt:read'),
  ('QUALITY_MANAGER', 'purchasing:requisition:create'),
  ('QUALITY_MANAGER', 'purchasing:requisition:read'),
  ('PRODUCTION_PLANNER', 'purchasing:requisition:create'),
  ('PRODUCTION_PLANNER', 'purchasing:requisition:update'),
  ('PRODUCTION_PLANNER', 'purchasing:requisition:read'),
  ('MAINTENANCE_TECHNICIAN', 'purchasing:requisition:create'),
  ('MAINTENANCE_TECHNICIAN', 'purchasing:requisition:update'),
  ('MAINTENANCE_TECHNICIAN', 'purchasing:requisition:read'),
  ('WAREHOUSE_TEAM_LEAD', 'purchasing:requisition:create'),
  ('WAREHOUSE_TEAM_LEAD', 'purchasing:requisition:update'),
  ('WAREHOUSE_TEAM_LEAD', 'purchasing:requisition:read'),
  ('KEY_USER_PURCHASING', 'purchasing:contract:validate'),
  ('KEY_USER_PURCHASING', 'purchasing:evaluation:*'),
  ('KEY_USER_PURCHASING', 'supplierportal:account:*'),
  ('ACCOUNTANT', 'supplierportal:submission:*'),
  ('SUPPLIER_PORTAL', 'supplierportal:portal:*'),
  ('SUPPLIER_PORTAL', 'platform:dms:create')
) AS p(code, pattern) ON p.code = r.code;

INSERT INTO sod_execution_rule (code, process, description) VALUES
  ('PUR_MATCH_EXCEPTION', 'P2P', 'L''écart de rapprochement d''une facture est accepté par un autre utilisateur que le saisisseur.'),
  ('PUR_QUALITY_DECISION', 'P2P', 'La décision qualité sur une réception est prise par un autre utilisateur que le réceptionnaire.'),
  ('PUR_CONTRACT_VALIDATION', 'P2P', 'Le rédacteur d''un contrat fournisseur ne le valide pas.'),
  ('PUR_ORDER_RECEIPT', 'P2P', 'L''acheteur qui a émis le bon de commande ne réceptionne pas la marchandise.'),
  ('PUR_ORDER_INVOICE', 'P2P', 'L''émetteur du bon de commande n''enregistre pas la facture fournisseur.');
