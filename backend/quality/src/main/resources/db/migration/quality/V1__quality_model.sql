-- Quality (Q2R): instruments, control plans, inspections, non-conformities, CAPA, audits, HACCP, documents.
CREATE TABLE instrument (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    calibrated_on    DATE,
    calibration_days INTEGER NOT NULL DEFAULT 365 CHECK (calibration_days > 0),
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, code)
);

CREATE TABLE control_plan (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    version          INTEGER NOT NULL DEFAULT 1,
    name             VARCHAR(200) NOT NULL,
    item_id          UUID,
    trigger_kind     VARCHAR(12) NOT NULL CHECK (trigger_kind IN ('RECEIPT', 'PRODUCTION', 'STORAGE', 'ANY')),
    sample_size      INTEGER NOT NULL DEFAULT 1 CHECK (sample_size > 0),
    status           VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    validated_by     VARCHAR(100),
    validated_at     TIMESTAMPTZ,
    UNIQUE (company_id, code, version)
);
CREATE INDEX control_plan_item_idx ON control_plan (company_id, item_id, trigger_kind, status);

CREATE TABLE plan_characteristic (
    id               UUID PRIMARY KEY,
    plan_id          UUID NOT NULL REFERENCES control_plan (id),
    seq              INTEGER NOT NULL,
    name             VARCHAR(200) NOT NULL,
    kind             VARCHAR(12) NOT NULL CHECK (kind IN ('MEASURE', 'ATTRIBUTE')),
    unit             VARCHAR(20),
    min_value        NUMERIC(18, 4),
    max_value        NUMERIC(18, 4),
    method           VARCHAR(200),
    instrument_required BOOLEAN NOT NULL DEFAULT FALSE,
    reagent_required BOOLEAN NOT NULL DEFAULT FALSE,
    critical         BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE INDEX plan_characteristic_plan_idx ON plan_characteristic (plan_id, seq);

CREATE TABLE inspection (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    plan_id          UUID NOT NULL REFERENCES control_plan (id),
    lot_id           UUID NOT NULL,
    item_id          UUID NOT NULL,
    lot_number       VARCHAR(60) NOT NULL,
    origin           VARCHAR(20) NOT NULL,
    origin_ref       VARCHAR(100),
    sample_size      INTEGER NOT NULL,
    status           VARCHAR(12) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'SAMPLED', 'MEASURED', 'ACCEPTED', 'REJECTED', 'DEROGATION')),
    sampled_by       VARCHAR(100),
    sampled_at       TIMESTAMPTZ,
    measured_by      VARCHAR(100),
    conform          BOOLEAN,
    decided_by       VARCHAR(100),
    decided_at       TIMESTAMPTZ,
    decision_comment VARCHAR(1000),
    created_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX inspection_lot_idx ON inspection (lot_id);
CREATE INDEX inspection_status_idx ON inspection (company_id, status, created_at DESC);

CREATE TABLE inspection_result (
    id               UUID PRIMARY KEY,
    inspection_id    UUID NOT NULL REFERENCES inspection (id),
    characteristic_id UUID NOT NULL REFERENCES plan_characteristic (id),
    measured_value   NUMERIC(18, 4),
    attribute_ok     BOOLEAN,
    conform          BOOLEAN NOT NULL,
    instrument_id    UUID REFERENCES instrument (id),
    reagent_lot      VARCHAR(60),
    recorded_by      VARCHAR(100) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL,
    UNIQUE (inspection_id, characteristic_id)
);

CREATE TABLE nonconformity (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    source           VARCHAR(12) NOT NULL
        CHECK (source IN ('INSPECTION', 'HACCP', 'COLDCHAIN', 'CUSTOMER', 'SUPPLIER', 'AUDIT', 'INTERNAL')),
    source_ref       VARCHAR(100),
    lot_id           UUID,
    item_id          UUID,
    lot_number       VARCHAR(60),
    title            VARCHAR(300) NOT NULL,
    description      VARCHAR(4000),
    severity         VARCHAR(10) NOT NULL CHECK (severity IN ('MINOR', 'MAJOR', 'CRITICAL')),
    status           VARCHAR(20) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'FINANCE_PENDING', 'EXECUTIVE_PENDING', 'DECIDED', 'CLOSED')),
    declared_by      VARCHAR(100) NOT NULL,
    declared_at      TIMESTAMPTZ NOT NULL,
    disposition      VARCHAR(12) CHECK (disposition IN ('SCRAP', 'REWORK', 'DOWNGRADE', 'RETURN', 'USE_AS_IS')),
    disposition_reason VARCHAR(1000),
    disposition_by   VARCHAR(100),
    disposition_at   TIMESTAMPTZ,
    value_estimate   NUMERIC(20, 2),
    finance_by       VARCHAR(100),
    finance_at       TIMESTAMPTZ,
    cost_center      VARCHAR(40),
    executive_by     VARCHAR(100),
    executive_at     TIMESTAMPTZ,
    scrap_value      NUMERIC(20, 2),
    closed_by        VARCHAR(100),
    closed_at        TIMESTAMPTZ,
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX nonconformity_status_idx ON nonconformity (company_id, status, declared_at DESC);
CREATE INDEX nonconformity_lot_idx ON nonconformity (lot_id);

CREATE TABLE capa (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    kind             VARCHAR(12) NOT NULL CHECK (kind IN ('CORRECTIVE', 'PREVENTIVE')),
    nonconformity_id UUID REFERENCES nonconformity (id),
    finding_id       UUID,
    title            VARCHAR(300) NOT NULL,
    method           VARCHAR(12) CHECK (method IN ('FIVE_WHY', 'ISHIKAWA', 'EIGHT_D')),
    root_cause       VARCHAR(4000),
    owner            VARCHAR(100) NOT NULL,
    status           VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'PLAN_VALIDATED', 'IMPLEMENTED', 'CLOSED', 'INEFFECTIVE')),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    plan_validated_by VARCHAR(100),
    plan_validated_at TIMESTAMPTZ,
    implemented_by   VARCHAR(100),
    implemented_at   TIMESTAMPTZ,
    effectiveness_due DATE,
    effectiveness_by VARCHAR(100),
    effectiveness_at TIMESTAMPTZ,
    effectiveness_comment VARCHAR(2000),
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX capa_status_idx ON capa (company_id, status, effectiveness_due);

CREATE TABLE capa_action (
    id               UUID PRIMARY KEY,
    capa_id          UUID NOT NULL REFERENCES capa (id),
    seq              INTEGER NOT NULL,
    description      VARCHAR(1000) NOT NULL,
    owner            VARCHAR(100) NOT NULL,
    due_date         DATE NOT NULL,
    done_by          VARCHAR(100),
    done_at          TIMESTAMPTZ,
    evidence         VARCHAR(1000)
);
CREATE INDEX capa_action_capa_idx ON capa_action (capa_id, seq);

CREATE TABLE audit (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    kind             VARCHAR(12) NOT NULL CHECK (kind IN ('INTERNAL', 'SUPPLIER', 'HACCP', 'CUSTOMER', 'CERTIFICATION')),
    scope            VARCHAR(500) NOT NULL,
    partner_id       UUID,
    planned_date     DATE NOT NULL,
    lead_auditor     VARCHAR(100) NOT NULL,
    status           VARCHAR(12) NOT NULL DEFAULT 'PLANNED'
        CHECK (status IN ('PLANNED', 'IN_PROGRESS', 'REPORTED', 'CLOSED')),
    report           VARCHAR(4000),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    reported_at      TIMESTAMPTZ,
    closed_by        VARCHAR(100),
    closed_at        TIMESTAMPTZ,
    UNIQUE (company_id, number)
);
CREATE INDEX audit_planned_idx ON audit (company_id, planned_date DESC);

CREATE TABLE audit_finding (
    id               UUID PRIMARY KEY,
    audit_id         UUID NOT NULL REFERENCES audit (id),
    seq              INTEGER NOT NULL,
    severity         VARCHAR(12) NOT NULL CHECK (severity IN ('OBSERVATION', 'MINOR', 'MAJOR')),
    requirement      VARCHAR(300),
    description      VARCHAR(2000) NOT NULL,
    capa_id          UUID REFERENCES capa (id),
    recorded_by      VARCHAR(100) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX audit_finding_audit_idx ON audit_finding (audit_id, seq);

CREATE TABLE haccp_ccp (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    step             VARCHAR(200) NOT NULL,
    hazard           VARCHAR(500) NOT NULL,
    parameter        VARCHAR(100) NOT NULL,
    unit             VARCHAR(20),
    limit_min        NUMERIC(18, 4),
    limit_max        NUMERIC(18, 4),
    frequency_minutes INTEGER NOT NULL CHECK (frequency_minutes > 0),
    location_id      UUID,
    corrective_action VARCHAR(1000) NOT NULL,
    status           VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    validated_by     VARCHAR(100),
    validated_at     TIMESTAMPTZ,
    last_alert_at    TIMESTAMPTZ,
    UNIQUE (company_id, code)
);

CREATE TABLE haccp_record (
    id               UUID PRIMARY KEY,
    ccp_id           UUID NOT NULL REFERENCES haccp_ccp (id),
    measured_value   NUMERIC(18, 4) NOT NULL,
    within_limits    BOOLEAN NOT NULL,
    lot_number       VARCHAR(60),
    comment          VARCHAR(1000),
    recorded_by      VARCHAR(100) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL,
    nonconformity_id UUID REFERENCES nonconformity (id),
    verified_by      VARCHAR(100),
    verified_at      TIMESTAMPTZ
);
CREATE INDEX haccp_record_ccp_idx ON haccp_record (ccp_id, recorded_at DESC);
CREATE INDEX haccp_record_unverified_idx ON haccp_record (ccp_id) WHERE verified_by IS NULL;

CREATE TABLE quality_document (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    version          INTEGER NOT NULL,
    title            VARCHAR(300) NOT NULL,
    kind             VARCHAR(12) NOT NULL CHECK (kind IN ('PROCEDURE', 'SPEC', 'INSTRUCTION', 'FORM', 'HACCP_PLAN')),
    status           VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'APPROVED', 'OBSOLETE')),
    review_months    INTEGER NOT NULL DEFAULT 24 CHECK (review_months > 0),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    approved_by      VARCHAR(100),
    approved_at      TIMESTAMPTZ,
    review_due       DATE,
    UNIQUE (company_id, code, version)
);
