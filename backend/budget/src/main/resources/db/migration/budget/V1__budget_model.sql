-- Budgets: versions (one approved reference per company and year), monthly lines by account prefix
-- and cost centre, commitments (purchase orders…) and approved overruns.
CREATE TABLE budget_version (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    fiscal_year  INT NOT NULL,
    code         VARCHAR(30) NOT NULL,
    label        VARCHAR(200) NOT NULL,
    status       VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'ARCHIVED')),
    reference    BOOLEAN NOT NULL DEFAULT FALSE,
    based_on     UUID REFERENCES budget_version (id),
    prepared_by  VARCHAR(100) NOT NULL,
    prepared_at  TIMESTAMPTZ NOT NULL,
    validated_by VARCHAR(100),
    validated_at TIMESTAMPTZ,
    version      BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, fiscal_year, code)
);
CREATE UNIQUE INDEX budget_version_reference_idx ON budget_version (company_id, fiscal_year) WHERE reference;

CREATE TABLE budget_line (
    version_id     UUID NOT NULL REFERENCES budget_version (id),
    account_prefix VARCHAR(20) NOT NULL,
    cost_center    VARCHAR(40) NOT NULL DEFAULT '',
    month          INT NOT NULL CHECK (month BETWEEN 1 AND 12),
    amount         NUMERIC(20, 2) NOT NULL,
    PRIMARY KEY (version_id, account_prefix, cost_center, month)
);

CREATE TABLE commitment (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    source_module VARCHAR(30) NOT NULL,
    source_type   VARCHAR(40) NOT NULL,
    source_id     VARCHAR(100) NOT NULL,
    account       VARCHAR(20) NOT NULL,
    cost_center   VARCHAR(40) NOT NULL DEFAULT '',
    commitment_date DATE NOT NULL,
    amount        NUMERIC(20, 2) NOT NULL CHECK (amount > 0),
    consumed      NUMERIC(20, 2) NOT NULL DEFAULT 0,
    status        VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED', 'CANCELLED')),
    override_id   UUID,
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    UNIQUE (source_type, source_id)
);
CREATE INDEX commitment_open_idx ON commitment (company_id, account, cost_center) WHERE status = 'OPEN';

CREATE TABLE budget_override (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    fiscal_year  INT NOT NULL,
    account      VARCHAR(20) NOT NULL,
    cost_center  VARCHAR(40) NOT NULL DEFAULT '',
    amount       NUMERIC(20, 2) NOT NULL CHECK (amount > 0),
    reason       VARCHAR(1000) NOT NULL,
    status       VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requested_by VARCHAR(100) NOT NULL,
    requested_at TIMESTAMPTZ NOT NULL,
    decided_by   VARCHAR(100),
    decided_at   TIMESTAMPTZ
);
