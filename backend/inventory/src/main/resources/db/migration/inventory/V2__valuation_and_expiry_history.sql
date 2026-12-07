-- Phase 12: stock valuation controls and history (EXT-0169..0171), expiry history (EXT-0174).

-- Every change of the weighted average cost of an item (receipt, issue, return, revaluation, landed costs).
CREATE TABLE cost_history (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    item_id       UUID NOT NULL,
    cause         VARCHAR(20) NOT NULL,
    basis         VARCHAR(10) NOT NULL,
    quantity      NUMERIC(20, 3) NOT NULL,
    value         NUMERIC(20, 2) NOT NULL,
    unit_cost     NUMERIC(20, 4) NOT NULL,
    delta_value   NUMERIC(20, 2) NOT NULL,
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX cost_history_item_idx ON cost_history (company_id, item_id, created_at DESC);
CREATE RULE cost_history_no_update AS ON UPDATE TO cost_history DO INSTEAD NOTHING;
CREATE RULE cost_history_no_delete AS ON DELETE TO cost_history DO INSTEAD NOTHING;

-- Manual revaluation of the average cost: justified, validated by another user, posted.
CREATE TABLE revaluation (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    number          VARCHAR(40) NOT NULL,
    item_id         UUID NOT NULL,
    basis           VARCHAR(10) NOT NULL,
    quantity        NUMERIC(20, 3) NOT NULL,
    old_unit_cost   NUMERIC(20, 4) NOT NULL,
    new_unit_cost   NUMERIC(20, 4) NOT NULL,
    delta_value     NUMERIC(20, 2) NOT NULL,
    variance_pct    NUMERIC(9, 2),
    reason          VARCHAR(1000) NOT NULL,
    cost_center     VARCHAR(40),
    status          VARCHAR(10) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requested_by    VARCHAR(100) NOT NULL,
    requested_at    TIMESTAMPTZ NOT NULL,
    decided_by      VARCHAR(100),
    decided_at      TIMESTAMPTZ,
    decision_comment VARCHAR(1000),
    entry_number    VARCHAR(40),
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX revaluation_company_idx ON revaluation (company_id, requested_at DESC);

-- Stock valuation at a date: one line per item, reconciled with the stock accounts, validated by another user.
CREATE TABLE valuation_run (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    as_of         DATE NOT NULL,
    stock_value   NUMERIC(20, 2) NOT NULL,
    ledger_value  NUMERIC(20, 2) NOT NULL,
    difference    NUMERIC(20, 2) NOT NULL,
    reconciled    BOOLEAN NOT NULL,
    accounts      VARCHAR(4000) NOT NULL,
    lines_count   INTEGER NOT NULL,
    sha256        VARCHAR(64) NOT NULL,
    status        VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'VALIDATED')),
    run_by        VARCHAR(100) NOT NULL,
    run_at        TIMESTAMPTZ NOT NULL,
    validated_by  VARCHAR(100),
    validated_at  TIMESTAMPTZ,
    version       BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX valuation_run_company_idx ON valuation_run (company_id, run_at DESC);

CREATE TABLE valuation_line (
    run_id        UUID NOT NULL REFERENCES valuation_run (id),
    item_id       UUID NOT NULL,
    basis         VARCHAR(10) NOT NULL,
    stock_account VARCHAR(20) NOT NULL,
    quantity      NUMERIC(20, 3) NOT NULL,
    qty_primary   NUMERIC(20, 3) NOT NULL,
    qty_secondary NUMERIC(20, 3) NOT NULL,
    value         NUMERIC(20, 2) NOT NULL,
    unit_cost     NUMERIC(20, 4) NOT NULL,
    PRIMARY KEY (run_id, item_id)
);

-- Expiry date corrections (justified, validated by quality) and expiry events (alert, expiry, automatic block).
CREATE TABLE expiry_change (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    lot_id          UUID NOT NULL REFERENCES lot (id),
    old_expiry      DATE,
    new_expiry      DATE NOT NULL,
    reason          VARCHAR(1000) NOT NULL,
    status          VARCHAR(10) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requested_by    VARCHAR(100) NOT NULL,
    requested_at    TIMESTAMPTZ NOT NULL,
    decided_by      VARCHAR(100),
    decided_at      TIMESTAMPTZ,
    decision_comment VARCHAR(1000),
    version         BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX expiry_change_lot_idx ON expiry_change (lot_id, requested_at);

CREATE TABLE expiry_event (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    lot_id       UUID NOT NULL REFERENCES lot (id),
    event_type   VARCHAR(12) NOT NULL CHECK (event_type IN ('ALERT', 'EXPIRED', 'BLOCKED', 'CHANGED')),
    expiry_date  DATE,
    qty_primary  NUMERIC(18, 3) NOT NULL DEFAULT 0,
    qty_secondary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    detail       VARCHAR(1000),
    occurred_at  TIMESTAMPTZ NOT NULL
);
-- one alert / expiry / block per lot and expiry date (a corrected date can raise new events)
CREATE UNIQUE INDEX expiry_event_once_idx ON expiry_event (lot_id, event_type, expiry_date)
    WHERE event_type <> 'CHANGED';
CREATE INDEX expiry_event_company_idx ON expiry_event (company_id, occurred_at DESC);
