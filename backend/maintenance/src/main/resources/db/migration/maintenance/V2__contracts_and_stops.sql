-- Phase 12: contractor contracts (MAI-122) and planned equipment stops (MAI-123).

-- A contractor contract: validated by another user than its author (SoD MNT_CONTRACT_APPROVAL); a work order external
-- service may consume it within its ceiling (rule MNT_CONTRACT_CEILING), for covered equipment, while it is in force.
CREATE TABLE contract (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    supplier_id      UUID NOT NULL,
    kind             VARCHAR(30) NOT NULL,
    subject          VARCHAR(1000) NOT NULL,
    start_date       DATE NOT NULL,
    end_date         DATE NOT NULL,
    ceiling_amount   NUMERIC(20, 2) CHECK (ceiling_amount IS NULL OR ceiling_amount >= 0),
    response_hours   INTEGER CHECK (response_hours IS NULL OR response_hours > 0),
    notice_days      INTEGER NOT NULL DEFAULT 30 CHECK (notice_days >= 0),
    status           VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
                     CHECK (status IN ('DRAFT', 'ACTIVE', 'TERMINATED')),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    validated_by     VARCHAR(100),
    validated_at     TIMESTAMPTZ,
    terminated_by    VARCHAR(100),
    terminated_at    TIMESTAMPTZ,
    terminated_reason VARCHAR(1000),
    expiry_notified_at TIMESTAMPTZ,
    version          BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT contract_dates CHECK (end_date >= start_date),
    CONSTRAINT contract_code UNIQUE (company_id, code)
);
CREATE INDEX contract_company_status ON contract (company_id, status, end_date);
CREATE INDEX contract_supplier ON contract (supplier_id);

CREATE TABLE contract_equipment (
    contract_id      UUID NOT NULL REFERENCES contract (id),
    equipment_id     UUID NOT NULL REFERENCES equipment (id),
    PRIMARY KEY (contract_id, equipment_id)
);
CREATE INDEX contract_equipment_equipment ON contract_equipment (equipment_id);

ALTER TABLE wo_external ADD COLUMN contract_id UUID REFERENCES contract (id);
CREATE INDEX wo_external_contract ON wo_external (contract_id);

-- Planned stop of an equipment (maintenance window, regulatory inspection, cleaning…): requested by maintenance,
-- approved by production (SoD MNT_STOP_APPROVAL), started and ended with real times; unplanned stops are the
-- downtime of corrective work orders (see the stop register).
CREATE TABLE stop (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    equipment_id     UUID NOT NULL REFERENCES equipment (id),
    workorder_id     UUID REFERENCES workorder (id),
    cause            VARCHAR(40) NOT NULL,
    description      VARCHAR(1000) NOT NULL,
    planned_start    TIMESTAMPTZ NOT NULL,
    planned_end      TIMESTAMPTZ NOT NULL,
    actual_start     TIMESTAMPTZ,
    actual_end       TIMESTAMPTZ,
    status           VARCHAR(20) NOT NULL DEFAULT 'REQUESTED'
                     CHECK (status IN ('REQUESTED', 'APPROVED', 'IN_PROGRESS', 'ENDED', 'CANCELLED')),
    requested_by     VARCHAR(100) NOT NULL,
    requested_at     TIMESTAMPTZ NOT NULL,
    approved_by      VARCHAR(100),
    approved_at      TIMESTAMPTZ,
    started_by       VARCHAR(100),
    ended_by         VARCHAR(100),
    end_comment      VARCHAR(1000),
    cancelled_by     VARCHAR(100),
    cancel_reason    VARCHAR(1000),
    version          BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT stop_planned CHECK (planned_end > planned_start),
    CONSTRAINT stop_number UNIQUE (company_id, number)
);
CREATE INDEX stop_company_status ON stop (company_id, status, planned_start);
CREATE INDEX stop_equipment ON stop (equipment_id, planned_start);
