-- Tamper-evident audit trail: append-only, SHA-256 hash chain.
CREATE TABLE audit_log (
    seq         BIGSERIAL PRIMARY KEY,
    id          UUID NOT NULL UNIQUE,
    occurred_at TIMESTAMPTZ NOT NULL,
    actor       VARCHAR(100) NOT NULL,
    client_ip   VARCHAR(64),
    company_id  UUID,
    module      VARCHAR(50) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id   VARCHAR(100) NOT NULL,
    action      VARCHAR(50) NOT NULL,
    before_state JSONB,
    after_state  JSONB,
    diff        JSONB,
    reason      VARCHAR(2000),
    prev_hash   VARCHAR(64) NOT NULL,
    hash        VARCHAR(64) NOT NULL
);
CREATE INDEX audit_log_entity_idx ON audit_log (entity_type, entity_id);
CREATE INDEX audit_log_actor_idx ON audit_log (actor, occurred_at);
CREATE INDEX audit_log_time_idx ON audit_log (occurred_at);

CREATE FUNCTION audit_log_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'audit_log is append-only';
END $$;
CREATE TRIGGER audit_log_no_update BEFORE UPDATE OR DELETE OR TRUNCATE ON audit_log
  FOR EACH STATEMENT EXECUTE FUNCTION audit_log_immutable();

CREATE TABLE audit_verification (
    id          UUID PRIMARY KEY,
    verified_at TIMESTAMPTZ NOT NULL,
    entries     BIGINT NOT NULL,
    valid       BOOLEAN NOT NULL,
    first_broken_seq BIGINT,
    message     VARCHAR(1000)
);

-- Document numbering (gapless for fiscal documents).
CREATE TABLE numbering_format (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL REFERENCES company (id),
    document_type VARCHAR(60) NOT NULL,
    pattern     VARCHAR(120) NOT NULL,
    reset_policy VARCHAR(10) NOT NULL DEFAULT 'YEARLY' CHECK (reset_policy IN ('YEARLY', 'MONTHLY', 'NEVER')),
    per_site    BOOLEAN NOT NULL DEFAULT FALSE,
    gapless     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, document_type)
);

CREATE TABLE number_sequence (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    document_type VARCHAR(60) NOT NULL,
    period_key  VARCHAR(10) NOT NULL,
    site_code   VARCHAR(40) NOT NULL DEFAULT '-',
    next_value  BIGINT NOT NULL DEFAULT 1,
    UNIQUE (company_id, document_type, period_key, site_code)
);

-- Parameters and control rules (dated, per company or global).
CREATE TABLE parameter (
    id          UUID PRIMARY KEY,
    param_key   VARCHAR(150) NOT NULL,
    company_id  UUID,
    value_type  VARCHAR(10) NOT NULL CHECK (value_type IN ('STRING', 'DECIMAL', 'INTEGER', 'BOOLEAN', 'JSON')),
    param_value VARCHAR(4000) NOT NULL,
    valid_from  DATE NOT NULL DEFAULT DATE '2000-01-01',
    description VARCHAR(600),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX parameter_key_idx ON parameter (param_key, COALESCE(company_id, '00000000-0000-0000-0000-000000000000'::uuid), valid_from);

CREATE TABLE control_rule (
    id          UUID PRIMARY KEY,
    code        VARCHAR(100) NOT NULL,
    company_id  UUID,
    mode        VARCHAR(5) NOT NULL DEFAULT 'BLOCK' CHECK (mode IN ('BLOCK', 'WARN', 'OFF')),
    threshold   NUMERIC(20, 6),
    description VARCHAR(600) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX control_rule_code_idx ON control_rule (code, COALESCE(company_id, '00000000-0000-0000-0000-000000000000'::uuid));

-- Workflow engine
CREATE TABLE workflow_definition (
    id          UUID PRIMARY KEY,
    company_id  UUID,
    document_type VARCHAR(60) NOT NULL,
    name        VARCHAR(200) NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX workflow_definition_type_idx ON workflow_definition (document_type) WHERE active;

CREATE TABLE workflow_step (
    id          UUID PRIMARY KEY,
    definition_id UUID NOT NULL REFERENCES workflow_definition (id) ON DELETE CASCADE,
    sequence_no INT NOT NULL,
    name        VARCHAR(200) NOT NULL,
    approver_role VARCHAR(80) NOT NULL,
    min_amount  NUMERIC(20, 2),
    max_amount  NUMERIC(20, 2),
    condition_attribute VARCHAR(80),
    condition_values VARCHAR(1000),
    escalation_hours INT,
    escalation_role VARCHAR(80)
);

CREATE TABLE workflow_instance (
    id          UUID PRIMARY KEY,
    definition_id UUID NOT NULL REFERENCES workflow_definition (id),
    company_id  UUID,
    document_type VARCHAR(60) NOT NULL,
    document_id VARCHAR(100) NOT NULL,
    document_label VARCHAR(300),
    amount      NUMERIC(20, 2),
    attributes  JSONB,
    status      VARCHAR(15) NOT NULL,
    initiator   VARCHAR(100) NOT NULL,
    current_sequence INT,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX workflow_instance_doc_idx ON workflow_instance (document_type, document_id);

CREATE TABLE workflow_task (
    id          UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES workflow_instance (id),
    step_id     UUID NOT NULL REFERENCES workflow_step (id),
    sequence_no INT NOT NULL,
    step_name   VARCHAR(200) NOT NULL,
    approver_role VARCHAR(80) NOT NULL,
    status      VARCHAR(15) NOT NULL,
    due_at      TIMESTAMPTZ,
    escalated   BOOLEAN NOT NULL DEFAULT FALSE,
    decided_by  VARCHAR(100),
    on_behalf_of VARCHAR(100),
    decided_at  TIMESTAMPTZ,
    comment     VARCHAR(2000),
    signature   VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX workflow_task_pending_idx ON workflow_task (approver_role) WHERE status = 'PENDING';
CREATE INDEX workflow_task_instance_idx ON workflow_task (instance_id);

CREATE TABLE workflow_delegation (
    id          UUID PRIMARY KEY,
    delegator   VARCHAR(100) NOT NULL,
    delegate    VARCHAR(100) NOT NULL,
    role_code   VARCHAR(80),
    valid_from  DATE NOT NULL,
    valid_to    DATE NOT NULL,
    reason      VARCHAR(400),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CHECK (valid_to >= valid_from),
    CHECK (delegator <> delegate)
);
