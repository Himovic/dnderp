-- Planning: dated sales forecasts, MRP runs (net requirements, planned MAKE/BUY orders with their load) validated by
-- the planner, capacity check of work centres and finite-capacity scheduling proposals.
CREATE TABLE forecast (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    item_id      UUID NOT NULL,
    period       DATE NOT NULL,
    qty          NUMERIC(18, 3) NOT NULL CHECK (qty >= 0),
    entered_by   VARCHAR(100) NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, item_id, period)
);

CREATE TABLE mrp_run (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    number       VARCHAR(40) NOT NULL,
    horizon_to   DATE NOT NULL,
    status       VARCHAR(10) NOT NULL DEFAULT 'PROPOSED' CHECK (status IN ('PROPOSED', 'VALIDATED', 'DISCARDED')),
    stale_forecasts INTEGER NOT NULL DEFAULT 0,
    overloaded_days INTEGER NOT NULL DEFAULT 0,
    run_by       VARCHAR(100) NOT NULL,
    run_at       TIMESTAMPTZ NOT NULL,
    validated_by VARCHAR(100),
    validated_at TIMESTAMPTZ,
    override_reason VARCHAR(1000),
    UNIQUE (company_id, number)
);

CREATE TABLE planned_order (
    id           UUID PRIMARY KEY,
    run_id       UUID NOT NULL REFERENCES mrp_run (id),
    item_id      UUID NOT NULL,
    kind         VARCHAR(4) NOT NULL CHECK (kind IN ('MAKE', 'BUY')),
    gross        NUMERIC(18, 3) NOT NULL,
    available    NUMERIC(18, 3) NOT NULL,
    scheduled    NUMERIC(18, 3) NOT NULL,
    qty          NUMERIC(18, 3) NOT NULL,
    due_date     DATE NOT NULL,
    bom_id       UUID,
    workcenter_id UUID,
    load_hours   NUMERIC(10, 2) NOT NULL DEFAULT 0,
    production_order_id UUID
);
CREATE INDEX planned_order_run_idx ON planned_order (run_id);
