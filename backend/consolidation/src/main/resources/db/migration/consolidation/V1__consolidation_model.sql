-- Group consolidation: perimeters, members (method, ownership, functional currency), intercompany
-- partners, elimination rules, immutable runs with their lines (audit trail of every figure).
CREATE TABLE perimeter (
    id          UUID PRIMARY KEY,
    code        VARCHAR(30) NOT NULL UNIQUE,
    label       VARCHAR(200) NOT NULL,
    presentation_currency VARCHAR(3) NOT NULL DEFAULT 'EUR',
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE perimeter_member (
    perimeter_id UUID NOT NULL REFERENCES perimeter (id),
    company_id   UUID NOT NULL,
    method       VARCHAR(12) NOT NULL CHECK (method IN ('FULL', 'PROPORTIONAL', 'EXCLUDED')),
    ownership_pct NUMERIC(7, 4) NOT NULL CHECK (ownership_pct > 0 AND ownership_pct <= 100),
    functional_currency VARCHAR(3) NOT NULL DEFAULT 'DZD',
    PRIMARY KEY (perimeter_id, company_id)
);

-- Partner record, in the books of company_id, that represents another member
CREATE TABLE ic_partner (
    perimeter_id UUID NOT NULL REFERENCES perimeter (id),
    company_id   UUID NOT NULL,
    partner_id   UUID NOT NULL,
    counterpart_company_id UUID NOT NULL,
    PRIMARY KEY (perimeter_id, company_id, partner_id)
);

CREATE TABLE elimination_rule (
    perimeter_id   UUID NOT NULL REFERENCES perimeter (id),
    account_prefix VARCHAR(20) NOT NULL,
    label          VARCHAR(200) NOT NULL,
    PRIMARY KEY (perimeter_id, account_prefix)
);

CREATE TABLE consolidation_run (
    id           UUID PRIMARY KEY,
    perimeter_id UUID NOT NULL REFERENCES perimeter (id),
    period_from  DATE NOT NULL,
    period_to    DATE NOT NULL,
    currency     VARCHAR(3) NOT NULL,
    ic_mismatch  NUMERIC(20, 2) NOT NULL,
    balanced     BOOLEAN NOT NULL,
    run_by       VARCHAR(100) NOT NULL,
    run_at       TIMESTAMPTZ NOT NULL
);

CREATE TABLE consolidation_line (
    run_id        UUID NOT NULL REFERENCES consolidation_run (id),
    group_account VARCHAR(20) NOT NULL,
    company_id    UUID,
    kind          VARCHAR(12) NOT NULL CHECK (kind IN ('AGGREGATED', 'ELIMINATION', 'TRANSLATION', 'MINORITY')),
    amount_local  NUMERIC(20, 2) NOT NULL,
    rate          NUMERIC(20, 8),
    amount_group  NUMERIC(20, 2) NOT NULL
);
CREATE INDEX consolidation_line_run_idx ON consolidation_line (run_id, group_account);
