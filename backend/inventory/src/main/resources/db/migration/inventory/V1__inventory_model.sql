-- Inventory: lots with quality status, immutable movement ledger, dual-unit balances per item × lot ×
-- location, reservations (FEFO allocation), weighted average costs, inter-site transfers, counts.

CREATE TABLE lot (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    item_id         UUID NOT NULL,
    lot_number      VARCHAR(60) NOT NULL,
    expiry_date     DATE,
    production_date DATE,
    status          VARCHAR(12) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (status IN ('AVAILABLE', 'QUARANTINE', 'BLOCKED', 'NC')),
    status_reason   VARCHAR(1000),
    status_by       VARCHAR(100),
    release_first_by VARCHAR(100),
    origin_type     VARCHAR(20) NOT NULL,
    origin_ref      VARCHAR(100),
    supplier_id     UUID,
    created_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, item_id, lot_number)
);
CREATE INDEX lot_expiry_idx ON lot (company_id, expiry_date);

CREATE TABLE stock_balance (
    company_id    UUID NOT NULL,
    item_id       UUID NOT NULL,
    lot_id        UUID NOT NULL REFERENCES lot (id),
    location_id   UUID NOT NULL,
    qty_primary   NUMERIC(18, 3) NOT NULL DEFAULT 0,
    qty_secondary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    reserved_primary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    PRIMARY KEY (item_id, lot_id, location_id),
    CHECK (qty_primary >= 0),
    CHECK (reserved_primary >= 0 AND reserved_primary <= qty_primary)
);
CREATE INDEX stock_balance_location_idx ON stock_balance (location_id);
CREATE INDEX stock_balance_company_item_idx ON stock_balance (company_id, item_id);

-- Immutable ledger: corrections are new movements (reversal_of)
CREATE TABLE movement (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    movement_type VARCHAR(20) NOT NULL CHECK (movement_type IN ('RECEIPT', 'ISSUE', 'TRANSFER_OUT', 'TRANSFER_IN',
                     'RELOCATION', 'ADJUSTMENT', 'SCRAP', 'RETURN', 'STATUS', 'REVALUATION')),
    item_id       UUID NOT NULL,
    lot_id        UUID,
    from_location UUID,
    to_location   UUID,
    qty_primary   NUMERIC(18, 3) NOT NULL DEFAULT 0,
    qty_secondary NUMERIC(18, 3),
    value         NUMERIC(20, 2) NOT NULL DEFAULT 0,
    source_type   VARCHAR(40),
    source_id     VARCHAR(100),
    reason        VARCHAR(1000),
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    reversal_of   UUID REFERENCES movement (id)
);
CREATE INDEX movement_lot_idx ON movement (lot_id, created_at);
CREATE INDEX movement_item_idx ON movement (company_id, item_id, created_at);
CREATE INDEX movement_source_idx ON movement (source_type, source_id);
CREATE RULE movement_no_update AS ON UPDATE TO movement DO INSTEAD NOTHING;
CREATE RULE movement_no_delete AS ON DELETE TO movement DO INSTEAD NOTHING;

-- Weighted average cost (CUMP) per company and item, on the valuation basis of the item
CREATE TABLE item_cost (
    company_id    UUID NOT NULL,
    item_id       UUID NOT NULL,
    basis         VARCHAR(10) NOT NULL CHECK (basis IN ('PRIMARY', 'SECONDARY')),
    quantity      NUMERIC(20, 3) NOT NULL DEFAULT 0,
    value         NUMERIC(20, 2) NOT NULL DEFAULT 0,
    stock_account VARCHAR(20) NOT NULL,
    PRIMARY KEY (company_id, item_id)
);

CREATE TABLE reservation (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    item_id       UUID NOT NULL,
    lot_id        UUID NOT NULL REFERENCES lot (id),
    location_id   UUID NOT NULL,
    qty_primary   NUMERIC(18, 3) NOT NULL CHECK (qty_primary > 0),
    consumed_primary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    source_type   VARCHAR(40) NOT NULL,
    source_id     VARCHAR(100) NOT NULL,
    status        VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CONSUMED', 'CANCELLED')),
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX reservation_source_idx ON reservation (source_type, source_id);

CREATE TABLE transfer (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    from_warehouse UUID NOT NULL,
    to_location   UUID NOT NULL,
    status        VARCHAR(12) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'IN_TRANSIT', 'RECEIVED', 'CANCELLED')),
    vehicle       VARCHAR(60),
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    shipped_by    VARCHAR(100),
    shipped_at    TIMESTAMPTZ,
    received_by   VARCHAR(100),
    received_at   TIMESTAMPTZ,
    UNIQUE (company_id, number)
);

CREATE TABLE transfer_line (
    id            UUID PRIMARY KEY,
    transfer_id   UUID NOT NULL REFERENCES transfer (id),
    item_id       UUID NOT NULL,
    qty_primary   NUMERIC(18, 3) NOT NULL CHECK (qty_primary > 0),
    lot_id        UUID,
    from_location UUID,
    shipped_primary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    shipped_secondary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    received_primary NUMERIC(18, 3),
    received_secondary NUMERIC(18, 3),
    value         NUMERIC(20, 2) NOT NULL DEFAULT 0
);

CREATE TABLE count_session (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    number       VARCHAR(40) NOT NULL,
    kind         VARCHAR(8) NOT NULL CHECK (kind IN ('CYCLE', 'ANNUAL')),
    warehouse_id UUID NOT NULL,
    zone_code    VARCHAR(30),
    blind        BOOLEAN NOT NULL DEFAULT TRUE,
    status       VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'VALIDATED', 'CANCELLED')),
    created_by   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    validated_by VARCHAR(100),
    validated_at TIMESTAMPTZ,
    adjustment_value NUMERIC(20, 2),
    UNIQUE (company_id, number)
);

CREATE TABLE count_line (
    id            UUID PRIMARY KEY,
    session_id    UUID NOT NULL REFERENCES count_session (id),
    item_id       UUID NOT NULL,
    lot_id        UUID NOT NULL REFERENCES lot (id),
    location_id   UUID NOT NULL,
    expected_primary NUMERIC(18, 3) NOT NULL,
    expected_secondary NUMERIC(18, 3) NOT NULL,
    counted_primary NUMERIC(18, 3),
    counted_secondary NUMERIC(18, 3),
    counted_by    VARCHAR(100),
    counted_at    TIMESTAMPTZ,
    client_ref    VARCHAR(80),
    UNIQUE (session_id, item_id, lot_id, location_id)
);
