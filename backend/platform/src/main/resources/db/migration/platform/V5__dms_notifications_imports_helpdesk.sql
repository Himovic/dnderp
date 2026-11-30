-- Electronic document management (attachments on any entity).
CREATE TABLE document (
    id          UUID PRIMARY KEY,
    company_id  UUID,
    entity_type VARCHAR(100) NOT NULL,
    entity_id   VARCHAR(100) NOT NULL,
    doc_type    VARCHAR(60) NOT NULL DEFAULT 'OTHER',
    title       VARCHAR(300) NOT NULL,
    current_version INT NOT NULL DEFAULT 1,
    retention_until DATE NOT NULL,
    legal_hold  BOOLEAN NOT NULL DEFAULT FALSE,
    search_vector TSVECTOR,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX document_entity_idx ON document (entity_type, entity_id);
CREATE INDEX document_search_idx ON document USING gin (search_vector);

CREATE TABLE document_version (
    id          UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES document (id),
    version_no  INT NOT NULL,
    filename    VARCHAR(300) NOT NULL,
    content_type VARCHAR(150) NOT NULL,
    size_bytes  BIGINT NOT NULL,
    sha256      VARCHAR(64) NOT NULL,
    storage_key VARCHAR(300) NOT NULL,
    extracted_text TEXT,
    uploaded_by VARCHAR(100) NOT NULL,
    uploaded_at TIMESTAMPTZ NOT NULL,
    UNIQUE (document_id, version_no)
);

-- Notifications
CREATE TABLE notification (
    id          UUID PRIMARY KEY,
    recipient   VARCHAR(100) NOT NULL,
    category    VARCHAR(60) NOT NULL,
    title       VARCHAR(300) NOT NULL,
    body        VARCHAR(4000),
    link        VARCHAR(500),
    read_at     TIMESTAMPTZ,
    emailed     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL
);
CREATE INDEX notification_recipient_idx ON notification (recipient, created_at DESC);

CREATE TABLE webhook_subscription (
    id          UUID PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    url         VARCHAR(1000) NOT NULL,
    event_types VARCHAR(2000) NOT NULL,
    secret      VARCHAR(200) NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

-- Generic import / export
CREATE TABLE import_job (
    id          UUID PRIMARY KEY,
    object_type VARCHAR(60) NOT NULL,
    filename    VARCHAR(300) NOT NULL,
    mode        VARCHAR(12) NOT NULL CHECK (mode IN ('SIMULATION', 'COMMIT')),
    status      VARCHAR(15) NOT NULL,
    total_rows  INT NOT NULL DEFAULT 0,
    created_rows INT NOT NULL DEFAULT 0,
    updated_rows INT NOT NULL DEFAULT 0,
    unchanged_rows INT NOT NULL DEFAULT 0,
    rejected_rows INT NOT NULL DEFAULT 0,
    file_sha256 VARCHAR(64) NOT NULL,
    company_id  UUID,
    started_by  VARCHAR(100) NOT NULL,
    started_at  TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ
);

CREATE TABLE import_rejection (
    id          UUID PRIMARY KEY,
    job_id      UUID NOT NULL REFERENCES import_job (id),
    row_number  INT NOT NULL,
    field       VARCHAR(100),
    message     VARCHAR(1000) NOT NULL,
    raw_row     VARCHAR(4000)
);
CREATE INDEX import_rejection_job_idx ON import_rejection (job_id, row_number);

CREATE TABLE export_log (
    id          UUID PRIMARY KEY,
    actor       VARCHAR(100) NOT NULL,
    object_type VARCHAR(60) NOT NULL,
    format      VARCHAR(10) NOT NULL,
    row_count   INT NOT NULL,
    filters     VARCHAR(2000),
    exported_at TIMESTAMPTZ NOT NULL
);

-- Saved list views and favourites
CREATE TABLE saved_view (
    id          UUID PRIMARY KEY,
    owner       VARCHAR(100) NOT NULL,
    list_key    VARCHAR(100) NOT NULL,
    name        VARCHAR(200) NOT NULL,
    definition  JSONB NOT NULL,
    shared      BOOLEAN NOT NULL DEFAULT FALSE,
    is_default  BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX saved_view_owner_idx ON saved_view (owner, list_key);

CREATE TABLE favorite (
    id          UUID PRIMARY KEY,
    owner       VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id   VARCHAR(100) NOT NULL,
    label       VARCHAR(300) NOT NULL,
    link        VARCHAR(500) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    UNIQUE (owner, entity_type, entity_id)
);

-- Internal ERP helpdesk
CREATE TABLE helpdesk_ticket (
    id          UUID PRIMARY KEY,
    number      VARCHAR(40) NOT NULL UNIQUE,
    title       VARCHAR(300) NOT NULL,
    description TEXT NOT NULL,
    priority    VARCHAR(2) NOT NULL CHECK (priority IN ('P1', 'P2', 'P3', 'P4')),
    category    VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
    status      VARCHAR(15) NOT NULL,
    requester   VARCHAR(100) NOT NULL,
    assignee    VARCHAR(100),
    sla_due_at  TIMESTAMPTZ NOT NULL,
    escalated   BOOLEAN NOT NULL DEFAULT FALSE,
    resolved_at TIMESTAMPTZ,
    resolution  TEXT,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX helpdesk_ticket_status_idx ON helpdesk_ticket (status, priority);

CREATE TABLE helpdesk_comment (
    id          UUID PRIMARY KEY,
    ticket_id   UUID NOT NULL REFERENCES helpdesk_ticket (id),
    author      VARCHAR(100) NOT NULL,
    body        TEXT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL
);

-- Scheduled jobs (ShedLock + run history for the admin console)
CREATE TABLE shedlock (
    name        VARCHAR(64) PRIMARY KEY,
    lock_until  TIMESTAMP NOT NULL,
    locked_at   TIMESTAMP NOT NULL,
    locked_by   VARCHAR(255) NOT NULL
);

CREATE TABLE job_run (
    id          UUID PRIMARY KEY,
    job_name    VARCHAR(100) NOT NULL,
    started_at  TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    status      VARCHAR(10) NOT NULL,
    message     VARCHAR(2000)
);
CREATE INDEX job_run_name_idx ON job_run (job_name, started_at DESC);

-- Configuration transport between environments
CREATE TABLE transport_log (
    id          UUID PRIMARY KEY,
    direction   VARCHAR(6) NOT NULL CHECK (direction IN ('EXPORT', 'IMPORT')),
    package_version VARCHAR(60) NOT NULL,
    source_environment VARCHAR(20),
    sha256      VARCHAR(64) NOT NULL,
    summary     VARCHAR(4000),
    actor       VARCHAR(100) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL
);

-- Default parameters
INSERT INTO parameter (id, param_key, value_type, param_value, description, created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), 'dms.retention.years', 'INTEGER', '10', 'Durée de conservation légale par défaut des documents (années)', now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'helpdesk.sla.P1.hours', 'INTEGER', '4', 'Délai de résolution P1 (heures)', now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'helpdesk.sla.P2.hours', 'INTEGER', '8', 'Délai de résolution P2 (heures)', now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'helpdesk.sla.P3.hours', 'INTEGER', '24', 'Délai de résolution P3 (heures)', now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'helpdesk.sla.P4.hours', 'INTEGER', '72', 'Délai de résolution P4 (heures)', now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'helpdesk.escalation.role', 'STRING', 'ERP_ADMIN', 'Rôle notifié en cas de dépassement de SLA', now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'workflow.escalation.default.hours', 'INTEGER', '48', 'Délai d''escalade par défaut des tâches de validation', now(), 'system', now(), 'system');
