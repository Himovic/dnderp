-- Sales analysis (EXT-0133..0135): saved analysis definitions and the history of produced analyses, each reconciled
-- with the revenue posted in the ledger, frozen once validated.
CREATE TABLE analysis_view (
    id                UUID PRIMARY KEY,
    company_id        UUID NOT NULL,
    code              VARCHAR(40) NOT NULL,
    name              VARCHAR(200) NOT NULL,
    dimension         VARCHAR(20) NOT NULL CHECK (dimension IN ('CUSTOMER', 'ITEM', 'CHANNEL', 'SALESPERSON', 'MONTH')),
    compare_previous  BOOLEAN NOT NULL DEFAULT TRUE,
    low_margin_pct    NUMERIC(7, 3),
    created_by        VARCHAR(100) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_by        VARCHAR(100) NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    version           BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);

CREATE TABLE analysis_run (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    number          VARCHAR(40) NOT NULL,
    view_id         UUID REFERENCES analysis_view (id),
    dimension       VARCHAR(20) NOT NULL,
    date_from       DATE NOT NULL,
    date_to         DATE NOT NULL,
    revenue         NUMERIC(20, 2) NOT NULL,
    cost            NUMERIC(20, 2) NOT NULL,
    margin          NUMERIC(20, 2) NOT NULL,
    posted_revenue  NUMERIC(20, 2) NOT NULL,
    other_revenue   NUMERIC(20, 2) NOT NULL,
    difference      NUMERIC(20, 2) NOT NULL,
    reconciled      BOOLEAN NOT NULL,
    unposted        VARCHAR(4000),
    rows_count      INTEGER NOT NULL,
    rows_json       TEXT NOT NULL,
    sha256          VARCHAR(64) NOT NULL,
    status          VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'FROZEN')),
    run_by          VARCHAR(100) NOT NULL,
    run_at          TIMESTAMPTZ NOT NULL,
    frozen_by       VARCHAR(100),
    frozen_at       TIMESTAMPTZ,
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX analysis_run_company_idx ON analysis_run (company_id, run_at DESC);
CREATE INDEX invoice_date_idx ON invoice (company_id, invoice_date);
CREATE INDEX credit_note_customer_idx ON credit_note (company_id, customer_id, status);
CREATE INDEX customer_receipt_customer_idx ON customer_receipt (company_id, customer_id, receipt_date);
