-- Warehouse (WMS): putaway rules, tasks (putaway, picking) confirmed by scan, pick lists with a final
-- control before shipping, cross-docking, GS1-128 logistic labels (SSCC).

CREATE TABLE putaway_rule (
    id                UUID PRIMARY KEY,
    company_id        UUID NOT NULL,
    priority          INTEGER NOT NULL DEFAULT 100,
    storage_condition VARCHAR(10),
    item_type         VARCHAR(20),
    warehouse_id      UUID NOT NULL,
    zone_code         VARCHAR(30) NOT NULL,
    active            BOOLEAN NOT NULL DEFAULT TRUE,
    created_by        VARCHAR(100) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL
);
CREATE INDEX putaway_rule_company_idx ON putaway_rule (company_id, priority);

CREATE TABLE pick_list (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    source_type   VARCHAR(40) NOT NULL,
    source_id     VARCHAR(100) NOT NULL,
    customer_ref  VARCHAR(200),
    dock_location UUID,
    cross_dock    BOOLEAN NOT NULL DEFAULT FALSE,
    status        VARCHAR(12) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'PICKED', 'CONTROLLED', 'SHIPPED', 'CANCELLED')),
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    controlled_by VARCHAR(100),
    controlled_at TIMESTAMPTZ,
    shipped_by    VARCHAR(100),
    shipped_at    TIMESTAMPTZ,
    shipped_value NUMERIC(20, 2),
    version       BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX pick_list_source_idx ON pick_list (source_type, source_id);
CREATE INDEX pick_list_status_idx ON pick_list (company_id, status, created_at);

CREATE TABLE pick_line (
    id                 UUID PRIMARY KEY,
    pick_list_id       UUID NOT NULL REFERENCES pick_list (id),
    item_id            UUID NOT NULL,
    lot_id             UUID NOT NULL,
    lot_number         VARCHAR(60) NOT NULL,
    from_location      UUID NOT NULL,
    reserved_primary   NUMERIC(18, 3) NOT NULL,
    picked_primary     NUMERIC(18, 3),
    picked_secondary   NUMERIC(18, 3),
    picked_by          VARCHAR(100),
    picked_at          TIMESTAMPTZ,
    controlled_primary NUMERIC(18, 3),
    controlled_secondary NUMERIC(18, 3),
    sscc               VARCHAR(18)
);
CREATE INDEX pick_line_list_idx ON pick_line (pick_list_id);

CREATE TABLE task (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    number          VARCHAR(40) NOT NULL,
    kind            VARCHAR(10) NOT NULL CHECK (kind IN ('PUTAWAY', 'PICK', 'MOVE')),
    status          VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'DONE', 'CANCELLED')),
    item_id         UUID NOT NULL,
    lot_id          UUID,
    from_location   UUID,
    to_location     UUID,
    qty_primary     NUMERIC(18, 3) NOT NULL,
    qty_secondary   NUMERIC(18, 3),
    pick_line_id    UUID REFERENCES pick_line (id),
    source_type     VARCHAR(40),
    source_id       VARCHAR(100),
    assigned_to     VARCHAR(100),
    done_location   UUID,
    done_by         VARCHAR(100),
    done_at         TIMESTAMPTZ,
    client_ref      VARCHAR(80) UNIQUE,
    created_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX task_open_idx ON task (company_id, status, kind, created_at);

-- Logistic units: SSCC (AI 00) with GTIN/item, lot (10), expiry (17), net weight (3103)
CREATE TABLE logistic_label (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    sscc         VARCHAR(18) NOT NULL UNIQUE,
    item_id      UUID NOT NULL,
    lot_id       UUID,
    lot_number   VARCHAR(60),
    expiry_date  DATE,
    qty_primary  NUMERIC(18, 3) NOT NULL,
    net_weight   NUMERIC(18, 3),
    gs1_data     VARCHAR(200) NOT NULL,
    printed_by   VARCHAR(100) NOT NULL,
    printed_at   TIMESTAMPTZ NOT NULL
);
CREATE INDEX logistic_label_lot_idx ON logistic_label (lot_id);

CREATE SEQUENCE sscc_serial START WITH 1;
