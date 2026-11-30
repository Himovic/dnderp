-- Organisation: unlimited companies, sites and calendars.
CREATE TABLE company (
    id              UUID PRIMARY KEY,
    code            VARCHAR(40)  NOT NULL UNIQUE,
    name            VARCHAR(200) NOT NULL,
    currency        VARCHAR(3)      NOT NULL DEFAULT 'DZD',
    timezone        VARCHAR(60)  NOT NULL DEFAULT 'Africa/Algiers',
    weekend_days    VARCHAR(40)  NOT NULL DEFAULT 'FRIDAY,SATURDAY',
    fiscal_year_start_month INT  NOT NULL DEFAULT 1 CHECK (fiscal_year_start_month BETWEEN 1 AND 12),
    country         VARCHAR(2)      NOT NULL DEFAULT 'DZ',
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE site (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL REFERENCES company (id),
    code        VARCHAR(40)  NOT NULL,
    name        VARCHAR(200) NOT NULL,
    kind        VARCHAR(30)  NOT NULL DEFAULT 'PLANT',
    wilaya      VARCHAR(80),
    commune     VARCHAR(80),
    address     VARCHAR(400),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);

CREATE TABLE holiday (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL REFERENCES company (id),
    holiday_date DATE NOT NULL,
    label       VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, holiday_date)
);

-- IAM
CREATE TABLE permission (
    code        VARCHAR(150) PRIMARY KEY,
    module      VARCHAR(50)  NOT NULL,
    description VARCHAR(400)
);

CREATE TABLE app_role (
    id          UUID PRIMARY KEY,
    code        VARCHAR(80)  NOT NULL UNIQUE,
    label_fr    VARCHAR(200) NOT NULL,
    label_ar    VARCHAR(200),
    label_en    VARCHAR(200),
    system_role BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_required BOOLEAN NOT NULL DEFAULT FALSE,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE role_permission (
    role_id     UUID NOT NULL REFERENCES app_role (id) ON DELETE CASCADE,
    pattern     VARCHAR(150) NOT NULL,
    PRIMARY KEY (role_id, pattern)
);

CREATE TABLE user_account (
    id          UUID PRIMARY KEY,
    username    VARCHAR(100) NOT NULL UNIQUE,
    display_name VARCHAR(200) NOT NULL,
    email       VARCHAR(200),
    subject     VARCHAR(100),
    manager_username VARCHAR(100),
    valid_from  DATE NOT NULL DEFAULT CURRENT_DATE,
    valid_to    DATE,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    locale      VARCHAR(5) NOT NULL DEFAULT 'fr',
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE role_assignment (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES user_account (id),
    role_id     UUID NOT NULL REFERENCES app_role (id),
    scope_type  VARCHAR(30) NOT NULL DEFAULT 'GLOBAL',
    scope_value VARCHAR(100) NOT NULL DEFAULT '*',
    valid_from  DATE NOT NULL DEFAULT CURRENT_DATE,
    valid_to    DATE,
    sod_override_id UUID,
    revoked     BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_reason VARCHAR(400),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX role_assignment_user_idx ON role_assignment (user_id) WHERE NOT revoked;
CREATE INDEX role_assignment_role_idx ON role_assignment (role_id) WHERE NOT revoked;

-- Segregation of duties
CREATE TABLE sod_rule (
    id          UUID PRIMARY KEY,
    code        VARCHAR(80) NOT NULL UNIQUE,
    process     VARCHAR(30) NOT NULL,
    description VARCHAR(600) NOT NULL,
    permission_a VARCHAR(150) NOT NULL,
    permission_b VARCHAR(150) NOT NULL,
    severity    VARCHAR(10) NOT NULL DEFAULT 'BLOCK' CHECK (severity IN ('BLOCK', 'ALERT')),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE sod_override (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES user_account (id),
    role_id     UUID NOT NULL REFERENCES app_role (id),
    scope_type  VARCHAR(30) NOT NULL,
    scope_value VARCHAR(100) NOT NULL,
    rule_codes  VARCHAR(1000) NOT NULL,
    justification VARCHAR(2000) NOT NULL,
    status      VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    requested_by VARCHAR(100) NOT NULL,
    decided_by  VARCHAR(100),
    decided_at  TIMESTAMPTZ,
    valid_to    DATE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE sod_execution_rule (
    code        VARCHAR(80) PRIMARY KEY,
    process     VARCHAR(30) NOT NULL,
    description VARCHAR(600) NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE access_review_campaign (
    id          UUID PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    status      VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    opened_by   VARCHAR(100) NOT NULL,
    closed_by   VARCHAR(100),
    closed_at   TIMESTAMPTZ,
    minutes     TEXT,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE access_review_item (
    id          UUID PRIMARY KEY,
    campaign_id UUID NOT NULL REFERENCES access_review_campaign (id),
    assignment_id UUID NOT NULL REFERENCES role_assignment (id),
    username    VARCHAR(100) NOT NULL,
    role_code   VARCHAR(80) NOT NULL,
    scope       VARCHAR(140) NOT NULL,
    reviewer    VARCHAR(100),
    conflicts   VARCHAR(1000),
    decision    VARCHAR(10),
    decided_by  VARCHAR(100),
    decided_at  TIMESTAMPTZ,
    comment     VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX access_review_item_campaign_idx ON access_review_item (campaign_id);
