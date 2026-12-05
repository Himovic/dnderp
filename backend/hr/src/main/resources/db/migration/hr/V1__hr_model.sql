-- Human resources: organisation, salary grid, positions and skills, hiring, employee files, career, leave and
-- absences, training, authorisations, appraisals, exits.
CREATE TABLE org_unit (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    parent_id        UUID REFERENCES org_unit (id),
    manager_username VARCHAR(100),
    cost_center      VARCHAR(40),
    created_at       TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, code)
);
CREATE INDEX org_unit_parent_idx ON org_unit (parent_id);

CREATE TABLE grade (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    min_salary       NUMERIC(20, 2) NOT NULL CHECK (min_salary >= 0),
    max_salary       NUMERIC(20, 2) NOT NULL,
    CHECK (max_salary >= min_salary),
    UNIQUE (company_id, code)
);

CREATE TABLE position (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    title            VARCHAR(200) NOT NULL,
    org_unit_id      UUID NOT NULL REFERENCES org_unit (id),
    grade_id         UUID NOT NULL REFERENCES grade (id),
    headcount_budget INTEGER NOT NULL CHECK (headcount_budget >= 0),
    UNIQUE (company_id, code)
);

CREATE TABLE skill (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    kind             VARCHAR(14) NOT NULL CHECK (kind IN ('SKILL', 'AUTHORIZATION')),
    validity_months  INTEGER CHECK (validity_months > 0),
    UNIQUE (company_id, code)
);

CREATE TABLE position_skill (
    position_id      UUID NOT NULL REFERENCES position (id),
    skill_id         UUID NOT NULL REFERENCES skill (id),
    required_level   INTEGER NOT NULL CHECK (required_level BETWEEN 1 AND 4),
    PRIMARY KEY (position_id, skill_id)
);

CREATE TABLE employee (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    matricule        VARCHAR(40) NOT NULL,
    first_name       VARCHAR(100) NOT NULL,
    last_name        VARCHAR(100) NOT NULL,
    birth_date       DATE,
    nin              VARCHAR(40),
    cnas_number      VARCHAR(40),
    org_unit_id      UUID NOT NULL REFERENCES org_unit (id),
    position_id      UUID NOT NULL REFERENCES position (id),
    grade_id         UUID NOT NULL REFERENCES grade (id),
    base_salary      NUMERIC(20, 2) NOT NULL CHECK (base_salary >= 0),
    contract_type    VARCHAR(10) NOT NULL CHECK (contract_type IN ('CDI', 'CDD', 'APPRENTI', 'STAGE')),
    hire_date        DATE NOT NULL,
    contract_end     DATE,
    username         VARCHAR(100),
    bank_rib         VARCHAR(40),
    status           VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'EXITING', 'EXITED')),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    validated_by     VARCHAR(100),
    validated_at     TIMESTAMPTZ,
    exit_date        DATE,
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, matricule)
);
CREATE INDEX employee_org_idx ON employee (company_id, org_unit_id, status);
CREATE UNIQUE INDEX employee_username_idx ON employee (company_id, username) WHERE username IS NOT NULL;

CREATE TABLE hiring_request (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    position_id      UUID NOT NULL REFERENCES position (id),
    candidate_name   VARCHAR(200) NOT NULL,
    proposed_salary  NUMERIC(20, 2) NOT NULL,
    contract_type    VARCHAR(10) NOT NULL,
    start_date       DATE NOT NULL,
    justification    VARCHAR(2000) NOT NULL,
    out_of_grid      BOOLEAN NOT NULL DEFAULT FALSE,
    status           VARCHAR(10) NOT NULL DEFAULT 'SUBMITTED'
        CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'HIRED')),
    requested_by     VARCHAR(100) NOT NULL,
    requested_at     TIMESTAMPTZ NOT NULL,
    decided_by       VARCHAR(100),
    decision_comment VARCHAR(1000),
    employee_id      UUID REFERENCES employee (id),
    UNIQUE (company_id, number)
);

CREATE TABLE employee_event (
    id               UUID PRIMARY KEY,
    employee_id      UUID NOT NULL REFERENCES employee (id),
    kind             VARCHAR(20) NOT NULL,
    effective_date   DATE NOT NULL,
    before_value     VARCHAR(500),
    after_value      VARCHAR(500),
    comment          VARCHAR(1000),
    recorded_by      VARCHAR(100) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX employee_event_idx ON employee_event (employee_id, effective_date DESC);

CREATE TABLE employee_skill (
    employee_id      UUID NOT NULL REFERENCES employee (id),
    skill_id         UUID NOT NULL REFERENCES skill (id),
    level            INTEGER NOT NULL CHECK (level BETWEEN 1 AND 4),
    obtained_on      DATE NOT NULL,
    expires_on       DATE,
    PRIMARY KEY (employee_id, skill_id)
);
CREATE INDEX employee_skill_expiry_idx ON employee_skill (expires_on) WHERE expires_on IS NOT NULL;

CREATE TABLE leave_type (
    company_id       UUID NOT NULL,
    code             VARCHAR(20) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    paid             BOOLEAN NOT NULL,
    uses_balance     BOOLEAN NOT NULL,
    PRIMARY KEY (company_id, code)
);

CREATE TABLE leave_carry (
    employee_id      UUID NOT NULL REFERENCES employee (id),
    year             INTEGER NOT NULL,
    carried_days     NUMERIC(8, 2) NOT NULL,
    closed_by        VARCHAR(100) NOT NULL,
    closed_at        TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (employee_id, year)
);

CREATE TABLE leave_request (
    id               UUID PRIMARY KEY,
    employee_id      UUID NOT NULL REFERENCES employee (id),
    leave_type       VARCHAR(20) NOT NULL,
    start_date       DATE NOT NULL,
    end_date         DATE NOT NULL,
    days             NUMERIC(8, 2) NOT NULL CHECK (days > 0),
    reason           VARCHAR(1000),
    status           VARCHAR(10) NOT NULL DEFAULT 'SUBMITTED'
        CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'CANCELLED')),
    requested_by     VARCHAR(100) NOT NULL,
    requested_at     TIMESTAMPTZ NOT NULL,
    decided_by       VARCHAR(100),
    decided_at       TIMESTAMPTZ,
    decision_comment VARCHAR(1000),
    CHECK (end_date >= start_date)
);
CREATE INDEX leave_request_idx ON leave_request (employee_id, start_date);

CREATE TABLE absence (
    id               UUID PRIMARY KEY,
    employee_id      UUID NOT NULL REFERENCES employee (id),
    kind             VARCHAR(14) NOT NULL CHECK (kind IN ('SICK', 'UNJUSTIFIED', 'AUTHORIZED', 'ACCIDENT')),
    start_date       DATE NOT NULL,
    end_date         DATE NOT NULL,
    days             NUMERIC(8, 2) NOT NULL CHECK (days > 0),
    paid             BOOLEAN NOT NULL,
    comment          VARCHAR(1000),
    recorded_by      VARCHAR(100) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX absence_idx ON absence (employee_id, start_date);

CREATE TABLE training_need (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    employee_id      UUID NOT NULL REFERENCES employee (id),
    skill_id         UUID REFERENCES skill (id),
    reason           VARCHAR(1000) NOT NULL,
    status           VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'PLANNED', 'DONE')),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL
);

CREATE TABLE training_session (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    title            VARCHAR(300) NOT NULL,
    skill_id         UUID REFERENCES skill (id),
    provider_id      UUID,
    start_date       DATE NOT NULL,
    end_date         DATE NOT NULL,
    hours            NUMERIC(8, 2) NOT NULL CHECK (hours > 0),
    cost             NUMERIC(20, 2) NOT NULL CHECK (cost >= 0),
    status           VARCHAR(10) NOT NULL DEFAULT 'PLANNED' CHECK (status IN ('PLANNED', 'DONE', 'PAID')),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    completed_by     VARCHAR(100),
    payment_validated_by VARCHAR(100),
    payment_validated_at TIMESTAMPTZ,
    UNIQUE (company_id, number)
);

CREATE TABLE training_enrolment (
    session_id       UUID NOT NULL REFERENCES training_session (id),
    employee_id      UUID NOT NULL REFERENCES employee (id),
    need_id          UUID REFERENCES training_need (id),
    attended         BOOLEAN,
    hot_score        INTEGER CHECK (hot_score BETWEEN 1 AND 5),
    cold_score       INTEGER CHECK (cold_score BETWEEN 1 AND 5),
    PRIMARY KEY (session_id, employee_id)
);

CREATE TABLE evaluation_campaign (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    year             INTEGER NOT NULL,
    status           VARCHAR(12) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CALIBRATED', 'CLOSED')),
    raise_envelope   NUMERIC(20, 2),
    calibrated_by    VARCHAR(100),
    envelope_validated_by VARCHAR(100),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, year)
);

CREATE TABLE evaluation (
    id               UUID PRIMARY KEY,
    campaign_id      UUID NOT NULL REFERENCES evaluation_campaign (id),
    employee_id      UUID NOT NULL REFERENCES employee (id),
    evaluator        VARCHAR(100) NOT NULL,
    score            INTEGER NOT NULL CHECK (score BETWEEN 1 AND 5),
    comment          VARCHAR(2000),
    calibrated_score INTEGER CHECK (calibrated_score BETWEEN 1 AND 5),
    proposed_raise   NUMERIC(20, 2) NOT NULL DEFAULT 0,
    evaluated_at     TIMESTAMPTZ NOT NULL,
    UNIQUE (campaign_id, employee_id)
);

CREATE TABLE employee_exit (
    id               UUID PRIMARY KEY,
    employee_id      UUID NOT NULL REFERENCES employee (id) UNIQUE,
    exit_date        DATE NOT NULL,
    reason           VARCHAR(20) NOT NULL CHECK (reason IN ('RESIGNATION', 'END_OF_CONTRACT', 'DISMISSAL', 'RETIREMENT',
        'MUTUAL')),
    leave_days       NUMERIC(8, 2) NOT NULL,
    leave_indemnity  NUMERIC(20, 2) NOT NULL,
    severance        NUMERIC(20, 2) NOT NULL,
    total            NUMERIC(20, 2) NOT NULL,
    it_returned      BOOLEAN NOT NULL DEFAULT FALSE,
    badge_returned   BOOLEAN NOT NULL DEFAULT FALSE,
    vehicle_returned BOOLEAN NOT NULL DEFAULT FALSE,
    discharge_signed BOOLEAN NOT NULL DEFAULT FALSE,
    computed_by      VARCHAR(100) NOT NULL,
    computed_at      TIMESTAMPTZ NOT NULL,
    access_revoked_by VARCHAR(100),
    access_revoked_at TIMESTAMPTZ,
    status           VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    closed_by        VARCHAR(100),
    closed_at        TIMESTAMPTZ
);
