-- Production: work centres, bills of materials (assembly and disassembly / cutting with standard yields) validated
-- by another user, routings, production orders with a frozen snapshot of the BOM, lot consumptions, declarations
-- (output, scrap, downtime) and financial closing.
CREATE TABLE workcenter (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(30) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    hours_per_day    NUMERIC(6, 2) NOT NULL CHECK (hours_per_day > 0),
    cost_per_hour    NUMERIC(14, 2) NOT NULL DEFAULT 0,
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (company_id, code)
);

CREATE TABLE bom (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    kind             VARCHAR(12) NOT NULL CHECK (kind IN ('ASSEMBLY', 'DISASSEMBLY')),
    item_id          UUID NOT NULL,
    base_qty         NUMERIC(18, 3) NOT NULL CHECK (base_qty > 0),
    version          INTEGER NOT NULL DEFAULT 1,
    status           VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    validated_by     VARCHAR(100),
    validated_at     TIMESTAMPTZ,
    UNIQUE (company_id, code, version)
);

-- Lines: INPUT components; OUTPUT / BYPRODUCT / WASTE results with their standard share of the input weight
CREATE TABLE bom_line (
    id               UUID PRIMARY KEY,
    bom_id           UUID NOT NULL REFERENCES bom (id),
    item_id          UUID,
    role             VARCHAR(10) NOT NULL CHECK (role IN ('INPUT', 'OUTPUT', 'BYPRODUCT', 'WASTE')),
    qty_per_base     NUMERIC(18, 3) NOT NULL DEFAULT 0,
    weight_ratio     NUMERIC(7, 4),
    cost_share       NUMERIC(7, 4),
    critical         BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE bom_operation (
    id               UUID PRIMARY KEY,
    bom_id           UUID NOT NULL REFERENCES bom (id),
    seq              INTEGER NOT NULL,
    name             VARCHAR(200) NOT NULL,
    workcenter_id    UUID NOT NULL REFERENCES workcenter (id),
    minutes_per_base NUMERIC(10, 2) NOT NULL
);

CREATE TABLE production_order (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    bom_id           UUID NOT NULL REFERENCES bom (id),
    item_id          UUID NOT NULL,
    kind             VARCHAR(12) NOT NULL,
    qty_planned      NUMERIC(18, 3) NOT NULL CHECK (qty_planned > 0),
    status           VARCHAR(12) NOT NULL DEFAULT 'CREATED'
        CHECK (status IN ('CREATED', 'RELEASED', 'IN_PROGRESS', 'COMPLETED', 'CLOSED', 'CANCELLED')),
    planned_start    DATE NOT NULL,
    planned_end      DATE,
    workcenter_id    UUID,
    cost_center      VARCHAR(40),
    source           VARCHAR(100),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    released_by      VARCHAR(100),
    released_at      TIMESTAMPTZ,
    completed_by     VARCHAR(100),
    completed_at     TIMESTAMPTZ,
    closed_by        VARCHAR(100),
    closed_at        TIMESTAMPTZ,
    input_weight     NUMERIC(18, 3) NOT NULL DEFAULT 0,
    output_weight    NUMERIC(18, 3) NOT NULL DEFAULT 0,
    scrap_weight     NUMERIC(18, 3) NOT NULL DEFAULT 0,
    consumed_value   NUMERIC(20, 2) NOT NULL DEFAULT 0,
    output_value     NUMERIC(20, 2) NOT NULL DEFAULT 0,
    variance         NUMERIC(20, 2),
    yield_pct        NUMERIC(7, 3),
    standard_yield_pct NUMERIC(7, 3),
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX production_order_status_idx ON production_order (company_id, status, planned_start);

CREATE TABLE order_line (
    id               UUID PRIMARY KEY,
    order_id         UUID NOT NULL REFERENCES production_order (id),
    item_id          UUID,
    role             VARCHAR(10) NOT NULL,
    required_primary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    weight_ratio     NUMERIC(7, 4),
    cost_share       NUMERIC(7, 4),
    critical         BOOLEAN NOT NULL DEFAULT TRUE,
    done_primary     NUMERIC(18, 3) NOT NULL DEFAULT 0,
    done_secondary   NUMERIC(18, 3) NOT NULL DEFAULT 0,
    done_value       NUMERIC(20, 2) NOT NULL DEFAULT 0
);
CREATE INDEX order_line_order_idx ON order_line (order_id);

CREATE TABLE consumption (
    id               UUID PRIMARY KEY,
    order_id         UUID NOT NULL REFERENCES production_order (id),
    item_id          UUID NOT NULL,
    lot_id           UUID NOT NULL,
    lot_number       VARCHAR(60),
    qty_primary      NUMERIC(18, 3) NOT NULL,
    qty_secondary    NUMERIC(18, 3),
    value            NUMERIC(20, 2) NOT NULL,
    consumed_by      VARCHAR(100) NOT NULL,
    consumed_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX consumption_lot_idx ON consumption (lot_id);
CREATE INDEX consumption_order_idx ON consumption (order_id);

CREATE TABLE declaration (
    id               UUID PRIMARY KEY,
    order_id         UUID NOT NULL REFERENCES production_order (id),
    kind             VARCHAR(10) NOT NULL CHECK (kind IN ('OUTPUT', 'SCRAP', 'DOWNTIME')),
    item_id          UUID,
    lot_id           UUID,
    lot_number       VARCHAR(60),
    qty_primary      NUMERIC(18, 3),
    qty_secondary    NUMERIC(18, 3),
    value            NUMERIC(20, 2),
    minutes          INTEGER,
    reason           VARCHAR(1000),
    declared_by      VARCHAR(100) NOT NULL,
    declared_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX declaration_order_idx ON declaration (order_id);
CREATE INDEX declaration_lot_idx ON declaration (lot_id);
