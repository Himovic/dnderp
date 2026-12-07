-- Interfaces (Annexe B), message journal with history, incidents, API clients and their call log.
CREATE TABLE interface_def (
    id                     UUID PRIMARY KEY,
    code                   VARCHAR(60) NOT NULL UNIQUE,
    name                   VARCHAR(200) NOT NULL,
    source_system          VARCHAR(100) NOT NULL,
    target_system          VARCHAR(100) NOT NULL,
    data_description       VARCHAR(1000),
    mode                   VARCHAR(10) NOT NULL CHECK (mode IN ('API', 'FILE', 'SMTP', 'BATCH', 'EVENT')),
    direction              VARCHAR(3) NOT NULL CHECK (direction IN ('IN', 'OUT')),
    handler_key            VARCHAR(100),
    event_types            VARCHAR(1000),
    endpoint_url           VARCHAR(500),
    secret_env             VARCHAR(100),
    company_id             UUID,
    expected_every_minutes INTEGER CHECK (expected_every_minutes > 0),
    volume_per_day         INTEGER,
    security_notes         VARCHAR(1000),
    error_handling         VARCHAR(1000),
    max_attempts           INTEGER NOT NULL DEFAULT 5 CHECK (max_attempts > 0),
    retry_delay_seconds    INTEGER NOT NULL DEFAULT 60 CHECK (retry_delay_seconds > 0),
    owner_role             VARCHAR(60) NOT NULL DEFAULT 'ERP_ADMIN',
    status                 VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACTIVE', 'INACTIVE')),
    updated_by             VARCHAR(100) NOT NULL,
    updated_at             TIMESTAMPTZ NOT NULL,
    validated_by           VARCHAR(100),
    validated_at           TIMESTAMPTZ,
    created_at             TIMESTAMPTZ NOT NULL,
    version                BIGINT NOT NULL DEFAULT 0,
    CHECK (direction = 'OUT' OR handler_key IS NOT NULL),
    CHECK (direction = 'IN' OR (endpoint_url IS NOT NULL AND event_types IS NOT NULL))
);

CREATE TABLE message (
    id               UUID PRIMARY KEY,
    interface_id     UUID NOT NULL REFERENCES interface_def (id),
    interface_code   VARCHAR(60) NOT NULL,
    direction        VARCHAR(3) NOT NULL,
    company_id       UUID,
    idempotency_key  VARCHAR(200),
    event_type       VARCHAR(200),
    payload          TEXT NOT NULL,
    payload_sha256   VARCHAR(64) NOT NULL,
    status           VARCHAR(12) NOT NULL CHECK (status IN ('RECEIVED', 'PROCESSING', 'PROCESSED', 'FAILED', 'DEAD',
                                                           'DISCARDED')),
    attempts         INTEGER NOT NULL DEFAULT 0,
    next_attempt_at  TIMESTAMPTZ,
    last_error       VARCHAR(2000),
    reference        VARCHAR(500),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    processed_at     TIMESTAMPTZ,
    fixed_by         VARCHAR(100),
    fixed_at         TIMESTAMPTZ
);
CREATE UNIQUE INDEX message_idempotency_uk ON message (interface_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX message_status_idx ON message (status, next_attempt_at);
CREATE INDEX message_interface_idx ON message (interface_id, created_at DESC);
CREATE INDEX message_created_idx ON message (created_at DESC);

CREATE TABLE message_event (
    id           UUID PRIMARY KEY,
    message_id   UUID NOT NULL REFERENCES message (id),
    at           TIMESTAMPTZ NOT NULL,
    actor        VARCHAR(100) NOT NULL,
    action       VARCHAR(20) NOT NULL,
    status_after VARCHAR(12) NOT NULL,
    detail       TEXT
);
CREATE INDEX message_event_idx ON message_event (message_id, at);

CREATE TABLE incident (
    id             UUID PRIMARY KEY,
    interface_code VARCHAR(60) NOT NULL,
    message_id     UUID REFERENCES message (id),
    kind           VARCHAR(20) NOT NULL CHECK (kind IN ('MESSAGE_FAILED', 'MESSAGE_DEAD', 'MESSAGE_STUCK',
                                                        'INTERFACE_SILENT')),
    status         VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'RESOLVED')),
    detail         VARCHAR(2000),
    raised_at      TIMESTAMPTZ NOT NULL,
    resolved_at    TIMESTAMPTZ,
    resolved_by    VARCHAR(100)
);
CREATE INDEX incident_status_idx ON incident (status, raised_at DESC);
CREATE INDEX incident_message_idx ON incident (message_id);

CREATE TABLE api_client (
    id                    UUID PRIMARY KEY,
    client_id             VARCHAR(60) NOT NULL UNIQUE,
    name                  VARCHAR(200) NOT NULL,
    company_id            UUID,
    role_code             VARCHAR(60) NOT NULL,
    key_prefix            VARCHAR(20) NOT NULL,
    key_hash              VARCHAR(64) NOT NULL UNIQUE,
    status                VARCHAR(10) NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'REVOKED')),
    expires_at            TIMESTAMPTZ NOT NULL,
    rate_limit_per_minute INTEGER NOT NULL CHECK (rate_limit_per_minute > 0),
    created_by            VARCHAR(100) NOT NULL,
    created_at            TIMESTAMPTZ NOT NULL,
    approved_by           VARCHAR(100),
    approved_at           TIMESTAMPTZ,
    rotated_at            TIMESTAMPTZ,
    revoked_by            VARCHAR(100),
    revoked_at            TIMESTAMPTZ,
    revoke_reason         VARCHAR(500),
    last_used_at          TIMESTAMPTZ
);

CREATE TABLE api_call (
    id          UUID PRIMARY KEY,
    client_id   VARCHAR(60) NOT NULL,
    at          TIMESTAMPTZ NOT NULL,
    method      VARCHAR(10) NOT NULL,
    path        VARCHAR(500) NOT NULL,
    status      INTEGER NOT NULL,
    duration_ms BIGINT NOT NULL
);
CREATE INDEX api_call_idx ON api_call (client_id, at DESC);
CREATE INDEX api_call_at_idx ON api_call (at DESC);
