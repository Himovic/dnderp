-- Phase 9 duties (HR, payroll, expenses). HR administration creates files, the HR manager (DRH) decides hires and
-- validates the payroll entry; the payroll officer computes, the HR manager validates, treasury pays (PCI 2); only
-- the security administration (platform:user:admin) revokes accesses at exit (PCI 5); every employee has a
-- self-service role (leave, payslips, expense reports). Editable in the role screens.
INSERT INTO app_role (id, code, label_fr, label_ar, label_en, system_role, mfa_required, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), v.code, v.fr, v.ar, v.en, TRUE, v.mfa, now(), 'system', now(), 'system'
FROM (VALUES ('PAYROLL_OFFICER', 'Gestionnaire paie', 'مسير الأجور', 'Payroll officer', TRUE),
             ('EMPLOYEE', 'Collaborateur (libre-service)', 'موظف (خدمة ذاتية)', 'Employee (self-service)', FALSE))
  AS v(code, fr, ar, en, mfa)
WHERE NOT EXISTS (SELECT 1 FROM app_role r WHERE r.code = v.code);

INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('HR_MANAGER', 'payroll:enrolment:validate'),
  ('HR_MANAGER', 'payroll:run:validate'),
  ('HR_MANAGER', 'payroll:run:read'),
  ('HR_MANAGER', 'platform:dms:read'),
  ('HR_MANAGER', 'platform:dms:create'),
  ('KEY_USER_HR', 'hr:organisation:*'),
  ('KEY_USER_HR', 'hr:employee:create'),
  ('KEY_USER_HR', 'hr:employee:update'),
  ('KEY_USER_HR', 'hr:document:create'),
  ('KEY_USER_HR', 'hr:offer:create'),
  ('KEY_USER_HR', 'hr:skill:*'),
  ('KEY_USER_HR', 'hr:training:create'),
  ('KEY_USER_HR', 'hr:training:update'),
  ('KEY_USER_HR', 'hr:absence:create'),
  ('KEY_USER_HR', 'hr:leave:admin'),
  ('KEY_USER_HR', 'hr:leave:update'),
  ('KEY_USER_HR', 'hr:leave:create'),
  ('KEY_USER_HR', 'hr:exit:create'),
  ('KEY_USER_HR', 'hr:exit:update'),
  ('KEY_USER_HR', 'platform:dms:read'),
  ('KEY_USER_HR', 'platform:dms:create'),
  ('PAYROLL_OFFICER', 'payroll:element:*'),
  ('PAYROLL_OFFICER', 'payroll:run:create'),
  ('PAYROLL_OFFICER', 'payroll:run:update'),
  ('PAYROLL_OFFICER', 'payroll:run:read'),
  ('PAYROLL_OFFICER', 'payroll:payslip:read'),
  ('PAYROLL_OFFICER', 'payroll:payment:read'),
  ('PAYROLL_OFFICER', 'payroll:config:*'),
  ('PAYROLL_OFFICER', 'hr:employee:read'),
  ('PAYROLL_OFFICER', 'hr:absence:create'),
  ('PAYROLL_OFFICER', 'hr:report:read'),
  ('TREASURER', 'payroll:payment:create'),
  ('TREASURER', 'payroll:payment:read'),
  ('TREASURER', 'payroll:run:read'),
  ('TREASURER', 'expenses:payment:create'),
  ('TREASURER', 'expenses:report:read'),
  ('ACCOUNTANT', 'expenses:control:validate'),
  ('ACCOUNTANT', 'expenses:report:read'),
  ('EXECUTIVE', 'hr:evaluation:admin'),
  ('EXECUTIVE', 'hr:*:read'),
  ('PRODUCTION_LEAD', 'hr:offer:create'),
  ('MAINTENANCE_MANAGER', 'hr:offer:create'),
  ('SECURITY_ADMIN', 'hr:employee:read'),
  ('EMPLOYEE', 'hr:leave:create'),
  ('EMPLOYEE', 'payroll:self:read'),
  ('EMPLOYEE', 'expenses:report:create'),
  ('EMPLOYEE', 'platform:dms:create')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('HR_HIRING', 'H2R', 'Le demandeur d''un recrutement ne le décide pas.'),
  ('HR_INTEGRATION', 'H2R', 'Le créateur d''une fiche salarié ne valide pas seul son entrée en paie.'),
  ('HR_LEAVE_APPROVAL', 'H2R', 'Un salarié n''approuve pas son propre congé.'),
  ('HR_TRAINING_PAYMENT', 'H2R', 'L''organisateur d''une formation n''en valide pas le paiement.'),
  ('HR_EVALUATION', 'H2R', 'Un évaluateur ne valide pas l''enveloppe d''augmentation.'),
  ('HR_EXIT', 'H2R', 'L''agent qui calcule le STC ne révoque pas les accès.'),
  ('PAY_VALIDATION', 'H2R', 'Le gestionnaire qui calcule la paie ne la valide pas.'),
  ('PAY_PAYMENT', 'H2R', 'Le calculateur ou le valideur de la paie n''exécute pas le virement.'),
  ('EXP_APPROVAL', 'H2R', 'L''auteur d''une note de frais ne l''approuve ni ne la contrôle.'),
  ('EXP_PAYMENT', 'H2R', 'L''approbateur ou le contrôleur d''une note de frais ne la rembourse pas.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
