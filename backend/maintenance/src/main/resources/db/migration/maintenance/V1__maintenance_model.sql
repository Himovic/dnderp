-- Maintenance (GMAO): equipment tree, counters, preventive plans, intervention requests, work orders with permits,
-- labour, spare parts, external services, acceptance and valuation; spare-part reorder points.
CREATE TABLE equipment (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    parent_id        UUID REFERENCES equipment (id),
    kind             VARCHAR(10) NOT NULL CHECK (kind IN ('SITE', 'LINE', 'EQUIPMENT', 'COMPONENT')),
    criticality      VARCHAR(1) NOT NULL DEFAULT 'B' CHECK (criticality IN ('A', 'B', 'C')),
    cost_center      VARCHAR(40),
    workcenter_id    UUID,
    location_id      UUID,
    supplier_id      UUID,
    serial_number    VARCHAR(100),
    commissioned_on  DATE,
    warranty_until   DATE,
    permit_required  BOOLEAN NOT NULL DEFAULT FALSE,
    status           VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DOWN', 'RETIRED')),
    down_since       TIMESTAMPTZ,
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);
CREATE INDEX equipment_parent_idx ON equipment (parent_id);

CREATE TABLE counter (
    id               UUID PRIMARY KEY,
    equipment_id     UUID NOT NULL REFERENCES equipment (id),
    code             VARCHAR(40) NOT NULL,
    unit             VARCHAR(20) NOT NULL,
    last_value       NUMERIC(18, 2) NOT NULL DEFAULT 0,
    last_read_at     TIMESTAMPTZ,
    UNIQUE (equipment_id, code)
);

CREATE TABLE counter_reading (
    id               UUID PRIMARY KEY,
    counter_id       UUID NOT NULL REFERENCES counter (id),
    value            NUMERIC(18, 2) NOT NULL,
    read_at          TIMESTAMPTZ NOT NULL,
    recorded_by      VARCHAR(100) NOT NULL
);
CREATE INDEX counter_reading_idx ON counter_reading (counter_id, read_at DESC);

CREATE TABLE preventive_plan (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    equipment_id     UUID NOT NULL REFERENCES equipment (id),
    trigger_kind     VARCHAR(10) NOT NULL CHECK (trigger_kind IN ('CALENDAR', 'COUNTER')),
    interval_days    INTEGER CHECK (interval_days > 0),
    counter_id       UUID REFERENCES counter (id),
    interval_value   NUMERIC(18, 2) CHECK (interval_value > 0),
    next_due_date    DATE,
    next_due_value   NUMERIC(18, 2),
    estimated_hours  NUMERIC(8, 2) NOT NULL DEFAULT 1,
    operations       VARCHAR(4000) NOT NULL,
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    CHECK ((trigger_kind = 'CALENDAR' AND interval_days IS NOT NULL AND next_due_date IS NOT NULL)
        OR (trigger_kind = 'COUNTER' AND counter_id IS NOT NULL AND interval_value IS NOT NULL)),
    UNIQUE (company_id, code)
);

CREATE TABLE plan_part (
    plan_id          UUID NOT NULL REFERENCES preventive_plan (id),
    item_id          UUID NOT NULL,
    qty              NUMERIC(18, 3) NOT NULL CHECK (qty > 0),
    PRIMARY KEY (plan_id, item_id)
);

CREATE TABLE request (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    equipment_id     UUID NOT NULL REFERENCES equipment (id),
    description      VARCHAR(2000) NOT NULL,
    criticality      VARCHAR(10) NOT NULL CHECK (criticality IN ('SAFETY', 'STOP', 'DEGRADED')),
    equipment_down   BOOLEAN NOT NULL DEFAULT FALSE,
    status           VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CONVERTED', 'REJECTED')),
    requested_by     VARCHAR(100) NOT NULL,
    requested_at     TIMESTAMPTZ NOT NULL,
    decided_by       VARCHAR(100),
    decision_comment VARCHAR(1000),
    workorder_id     UUID,
    UNIQUE (company_id, number)
);
CREATE INDEX request_status_idx ON request (company_id, status, requested_at DESC);

CREATE TABLE workorder (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    kind             VARCHAR(12) NOT NULL CHECK (kind IN ('PREVENTIVE', 'CORRECTIVE')),
    equipment_id     UUID NOT NULL REFERENCES equipment (id),
    request_id       UUID REFERENCES request (id),
    plan_id          UUID REFERENCES preventive_plan (id),
    due_key          VARCHAR(40),
    priority         INTEGER NOT NULL DEFAULT 2 CHECK (priority BETWEEN 1 AND 3),
    title            VARCHAR(300) NOT NULL,
    planned_date     DATE NOT NULL,
    due_date         DATE,
    status           VARCHAR(12) NOT NULL DEFAULT 'CREATED'
        CHECK (status IN ('CREATED', 'RELEASED', 'IN_PROGRESS', 'SUBMITTED', 'ACCEPTED', 'CLOSED', 'CANCELLED')),
    diagnosis        VARCHAR(4000),
    diagnosed_by     VARCHAR(100),
    permit_number    VARCHAR(60),
    permit_validated_by VARCHAR(100),
    permit_validated_at TIMESTAMPTZ,
    lockout          BOOLEAN NOT NULL DEFAULT FALSE,
    lockout_lifted_by VARCHAR(100),
    started_at       TIMESTAMPTZ,
    finished_at      TIMESTAMPTZ,
    report           VARCHAR(4000),
    labour_hours     NUMERIC(10, 2) NOT NULL DEFAULT 0,
    labour_cost      NUMERIC(20, 2) NOT NULL DEFAULT 0,
    parts_cost       NUMERIC(20, 2) NOT NULL DEFAULT 0,
    external_cost    NUMERIC(20, 2) NOT NULL DEFAULT 0,
    total_cost       NUMERIC(20, 2) NOT NULL DEFAULT 0,
    submitted_by     VARCHAR(100),
    submitted_at     TIMESTAMPTZ,
    accepted_by      VARCHAR(100),
    accepted_at      TIMESTAMPTZ,
    acceptance_comment VARCHAR(1000),
    closed_by        VARCHAR(100),
    closed_at        TIMESTAMPTZ,
    downtime_start   TIMESTAMPTZ,
    downtime_end     TIMESTAMPTZ,
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number),
    UNIQUE (plan_id, due_key)
);
CREATE INDEX workorder_status_idx ON workorder (company_id, status, planned_date);
CREATE INDEX workorder_equipment_idx ON workorder (equipment_id, created_at DESC);

CREATE TABLE wo_assignment (
    workorder_id     UUID NOT NULL REFERENCES workorder (id),
    technician       VARCHAR(100) NOT NULL,
    work_date        DATE NOT NULL,
    planned_hours    NUMERIC(8, 2) NOT NULL CHECK (planned_hours > 0),
    PRIMARY KEY (workorder_id, technician, work_date)
);
CREATE INDEX wo_assignment_date_idx ON wo_assignment (work_date, technician);

CREATE TABLE wo_labour (
    id               UUID PRIMARY KEY,
    workorder_id     UUID NOT NULL REFERENCES workorder (id),
    technician       VARCHAR(100) NOT NULL,
    work_date        DATE NOT NULL,
    hours            NUMERIC(8, 2) NOT NULL CHECK (hours > 0),
    recorded_by      VARCHAR(100) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL
);

CREATE TABLE wo_part (
    id               UUID PRIMARY KEY,
    workorder_id     UUID NOT NULL REFERENCES workorder (id),
    item_id          UUID NOT NULL,
    qty_planned      NUMERIC(18, 3) NOT NULL CHECK (qty_planned > 0),
    qty_issued       NUMERIC(18, 3) NOT NULL DEFAULT 0,
    qty_returned_plan BOOLEAN NOT NULL DEFAULT FALSE,
    value            NUMERIC(20, 2) NOT NULL DEFAULT 0
);

CREATE TABLE wo_part_allocation (
    id               UUID PRIMARY KEY,
    wo_part_id       UUID NOT NULL REFERENCES wo_part (id),
    lot_id           UUID NOT NULL,
    location_id      UUID NOT NULL,
    qty_remaining    NUMERIC(18, 3) NOT NULL
);
CREATE INDEX wo_part_allocation_idx ON wo_part_allocation (wo_part_id);

CREATE TABLE wo_part_issue (
    id               UUID PRIMARY KEY,
    wo_part_id       UUID NOT NULL REFERENCES wo_part (id),
    lot_id           UUID NOT NULL,
    location_id      UUID NOT NULL,
    qty              NUMERIC(18, 3) NOT NULL,
    value            NUMERIC(20, 2) NOT NULL,
    issued_by        VARCHAR(100) NOT NULL,
    issued_at        TIMESTAMPTZ NOT NULL
);

CREATE TABLE wo_external (
    id               UUID PRIMARY KEY,
    workorder_id     UUID NOT NULL REFERENCES workorder (id),
    supplier_id      UUID NOT NULL,
    description      VARCHAR(1000) NOT NULL,
    amount           NUMERIC(20, 2) NOT NULL CHECK (amount >= 0),
    requisition_id   UUID,
    report           VARCHAR(4000),
    reported_by      VARCHAR(100),
    reported_at      TIMESTAMPTZ,
    validated_by     VARCHAR(100),
    validated_at     TIMESTAMPTZ,
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL
);

CREATE TABLE spare_part (
    company_id       UUID NOT NULL,
    item_id          UUID NOT NULL,
    reorder_point    NUMERIC(18, 3) NOT NULL CHECK (reorder_point >= 0),
    reorder_qty      NUMERIC(18, 3) NOT NULL CHECK (reorder_qty > 0),
    cost_center      VARCHAR(40) NOT NULL,
    open_requisition_id UUID,
    PRIMARY KEY (company_id, item_id)
);
