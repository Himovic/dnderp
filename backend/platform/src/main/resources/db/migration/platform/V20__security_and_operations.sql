-- Phase 12: security hardening and operations (ADR 0020).

-- Access requests (SCE-040): a time-limited role is requested with a reason and validated by another user before the
-- assignment exists; expired assignments are closed by a scheduled job and traced.
CREATE TABLE access_request (
    id              UUID PRIMARY KEY,
    username        VARCHAR(100) NOT NULL,
    role_code       VARCHAR(100) NOT NULL,
    scope_type      VARCHAR(20) NOT NULL,
    scope_value     VARCHAR(200) NOT NULL,
    valid_from      DATE NOT NULL,
    valid_to        DATE NOT NULL,
    reason          VARCHAR(600) NOT NULL,
    status          VARCHAR(12) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    requested_by    VARCHAR(100) NOT NULL,
    requested_at    TIMESTAMPTZ NOT NULL,
    decided_by      VARCHAR(100),
    decided_at      TIMESTAMPTZ,
    decision_comment VARCHAR(600),
    assignment_id   UUID,
    version         BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX access_request_status_idx ON access_request (status, requested_at DESC);
CREATE INDEX access_request_user_idx ON access_request (username, requested_at DESC);

ALTER TABLE role_assignment ADD COLUMN expired_at TIMESTAMPTZ;
CREATE INDEX role_assignment_expiry_idx ON role_assignment (valid_to) WHERE NOT revoked AND expired_at IS NULL;

-- Login history (EXT-0408, EXT-0411): one row per SSO session seen by the API, and every refusal for missing MFA.
CREATE TABLE login_event (
    id          UUID PRIMARY KEY,
    username    VARCHAR(100) NOT NULL,
    session_id  VARCHAR(100),
    event_type  VARCHAR(20) NOT NULL CHECK (event_type IN ('LOGIN', 'MFA_REFUSED')),
    auth_time   TIMESTAMPTZ,
    amr         VARCHAR(200),
    acr         VARCHAR(40),
    mfa         BOOLEAN NOT NULL,
    client_id   VARCHAR(100),
    ip_address  VARCHAR(64),
    user_agent  VARCHAR(400),
    occurred_at TIMESTAMPTZ NOT NULL
);
CREATE UNIQUE INDEX login_event_session_idx ON login_event (username, session_id, event_type) WHERE session_id IS NOT NULL;
CREATE INDEX login_event_user_idx ON login_event (username, occurred_at DESC);
CREATE INDEX login_event_time_idx ON login_event (occurred_at DESC);

-- Backups (EXT-0421..0423): every run reported by the backup job, its integrity verification and restore tests.
CREATE TABLE backup_run (
    id            UUID PRIMARY KEY,
    number        VARCHAR(40) NOT NULL UNIQUE,
    kind          VARCHAR(20) NOT NULL,
    target        VARCHAR(400) NOT NULL,
    started_at    TIMESTAMPTZ NOT NULL,
    ended_at      TIMESTAMPTZ NOT NULL,
    status        VARCHAR(10) NOT NULL CHECK (status IN ('SUCCESS', 'FAILED')),
    size_bytes    BIGINT NOT NULL DEFAULT 0,
    sha256        VARCHAR(64),
    encrypted     BOOLEAN NOT NULL,
    detail        VARCHAR(2000),
    reported_by   VARCHAR(100) NOT NULL,
    verified_at   TIMESTAMPTZ,
    verified_by   VARCHAR(100),
    verification  VARCHAR(10) CHECK (verification IN ('OK', 'MISMATCH')),
    created_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX backup_run_time_idx ON backup_run (started_at DESC);

-- Disaster recovery exercises (EXT-0424..0426): restore of a backup, measured RTO / RPO against the parameterised
-- targets, audit chain verified on the restored database, validation by another user.
CREATE TABLE dr_exercise (
    id                UUID PRIMARY KEY,
    number            VARCHAR(40) NOT NULL UNIQUE,
    scenario          VARCHAR(400) NOT NULL,
    backup_id         UUID NOT NULL REFERENCES backup_run (id),
    incident_at       TIMESTAMPTZ NOT NULL,
    restored_at       TIMESTAMPTZ NOT NULL,
    rto_minutes       INTEGER NOT NULL,
    rpo_minutes       INTEGER NOT NULL,
    rto_target        INTEGER NOT NULL,
    rpo_target        INTEGER NOT NULL,
    audit_chain_ok    BOOLEAN NOT NULL,
    data_checks_ok    BOOLEAN NOT NULL,
    findings          VARCHAR(4000),
    status            VARCHAR(10) NOT NULL CHECK (status IN ('RECORDED', 'VALIDATED', 'REJECTED')),
    performed_by      VARCHAR(100) NOT NULL,
    performed_at      TIMESTAMPTZ NOT NULL,
    validated_by      VARCHAR(100),
    validated_at      TIMESTAMPTZ,
    validation_comment VARCHAR(600),
    version           BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX dr_exercise_time_idx ON dr_exercise (performed_at DESC);

-- Deployments and versions (EXT-0428, EXT-0429, EXT-0433, EXT-0434): one row per application version started in an
-- environment, with the migration level of every module schema.
CREATE TABLE deployment (
    id           UUID PRIMARY KEY,
    environment  VARCHAR(20) NOT NULL,
    app_version  VARCHAR(60) NOT NULL,
    git_commit   VARCHAR(60),
    build_time   TIMESTAMPTZ,
    migrations   VARCHAR(8000) NOT NULL,
    started_at   TIMESTAMPTZ NOT NULL,
    started_by   VARCHAR(100) NOT NULL
);
CREATE INDEX deployment_time_idx ON deployment (started_at DESC);

-- Reversibility exports (EXT-0439..0441): complete data of a company, requested, validated by another user, produced
-- with a manifest of row counts and SHA-256 fingerprints, downloads logged.
CREATE TABLE reversibility_export (
    id            UUID PRIMARY KEY,
    number        VARCHAR(40) NOT NULL UNIQUE,
    company_id    UUID NOT NULL,
    reason        VARCHAR(600) NOT NULL,
    status        VARCHAR(12) NOT NULL CHECK (status IN ('REQUESTED', 'PRODUCED', 'REJECTED')),
    requested_by  VARCHAR(100) NOT NULL,
    requested_at  TIMESTAMPTZ NOT NULL,
    validated_by  VARCHAR(100),
    validated_at  TIMESTAMPTZ,
    document_id   UUID,
    manifest      TEXT,
    sha256        VARCHAR(64),
    tables_count  INTEGER,
    rows_count    BIGINT,
    downloads     INTEGER NOT NULL DEFAULT 0,
    version       BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX reversibility_export_company_idx ON reversibility_export (company_id, requested_at DESC);

-- Duties. The ERP administrator requests accesses, the security administrator validates them and reads the login history;
-- the backup agent (technical role of the backup job) reports runs; the DSI (ERP administrator) records restore
-- exercises validated by the security administrator; a reversibility export is requested by the ERP administrator and
-- validated by the security administrator. Editable in the role screens.
INSERT INTO app_role (id, code, label_fr, label_ar, label_en, system_role, mfa_required, created_at, created_by,
                      updated_at, updated_by)
SELECT gen_random_uuid(), 'BACKUP_AGENT', 'Agent de sauvegarde (technique)', 'وكيل النسخ الاحتياطي (تقني)',
       'Backup agent (technical)', TRUE, FALSE, now(), 'system', now(), 'system'
WHERE NOT EXISTS (SELECT 1 FROM app_role WHERE code = 'BACKUP_AGENT');

INSERT INTO role_permission (role_id, pattern)
SELECT r.id, p.pattern FROM app_role r JOIN (VALUES
  ('ERP_ADMIN', 'platform:accessrequest:create'),
  ('ERP_ADMIN', 'platform:accessrequest:read'),
  ('ERP_ADMIN', 'platform:backup:read'),
  ('ERP_ADMIN', 'platform:backup:update'),
  ('ERP_ADMIN', 'platform:dr:create'),
  ('ERP_ADMIN', 'platform:dr:read'),
  ('ERP_ADMIN', 'platform:deployment:read'),
  ('ERP_ADMIN', 'platform:reversibility:create'),
  ('ERP_ADMIN', 'platform:reversibility:read'),
  ('SECURITY_ADMIN', 'platform:accessrequest:create'),
  ('SECURITY_ADMIN', 'platform:accessrequest:read'),
  ('SECURITY_ADMIN', 'platform:accessrequest:validate'),
  ('SECURITY_ADMIN', 'platform:security:read'),
  ('SECURITY_ADMIN', 'platform:backup:read'),
  ('SECURITY_ADMIN', 'platform:dr:read'),
  ('SECURITY_ADMIN', 'platform:dr:validate'),
  ('SECURITY_ADMIN', 'platform:deployment:read'),
  ('SECURITY_ADMIN', 'platform:reversibility:read'),
  ('SECURITY_ADMIN', 'platform:reversibility:validate'),
  ('BACKUP_AGENT', 'platform:backup:create')
) AS p(code, pattern) ON p.code = r.code
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.pattern = p.pattern);

INSERT INTO sod_execution_rule (code, process, description)
SELECT v.code, v.process, v.description FROM (VALUES
  ('IAM_ACCESS_REQUEST', 'IAM', 'Le demandeur d''un accès (ou son bénéficiaire) ne le valide pas.'),
  ('OPS_DR_VALIDATION', 'DSI', 'L''exécutant d''un exercice de restauration ne le valide pas.'),
  ('OPS_REVERSIBILITY_EXPORT', 'DSI', 'Le demandeur d''un export de réversibilité ne le valide pas.')
) AS v(code, process, description)
WHERE NOT EXISTS (SELECT 1 FROM sod_execution_rule s WHERE s.code = v.code);
