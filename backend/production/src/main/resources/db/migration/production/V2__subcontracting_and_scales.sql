-- Subcontracting orders (PRO-097): the components are issued to a subcontractor that returns the outputs; the agreed
-- service is accrued to work in progress as outputs come back and capitalised in their cost.
ALTER TABLE production_order ADD COLUMN subcontractor_id UUID;
ALTER TABLE production_order ADD COLUMN service_unit_price NUMERIC(18, 4);
ALTER TABLE production_order ADD COLUMN service_value NUMERIC(20, 2) NOT NULL DEFAULT 0;
ALTER TABLE production_order ADD COLUMN subcontract_reference VARCHAR(100);
CREATE INDEX production_order_subcontractor_idx ON production_order (company_id, subcontractor_id)
    WHERE subcontractor_id IS NOT NULL;

-- Connected scales: readings pushed by a scale gateway, used once by a consumption or a declaration (PCI 3 weighing);
-- a scale whose calibration is overdue is refused.
CREATE TABLE scale (
    id                 UUID PRIMARY KEY,
    company_id         UUID NOT NULL,
    code               VARCHAR(40) NOT NULL,
    name               VARCHAR(200) NOT NULL,
    workcenter_id      UUID REFERENCES workcenter (id),
    capacity_kg        NUMERIC(18, 3) NOT NULL CHECK (capacity_kg > 0),
    calibrated_on      DATE,
    calibration_days   INTEGER NOT NULL DEFAULT 365 CHECK (calibration_days > 0),
    active             BOOLEAN NOT NULL DEFAULT TRUE,
    created_by         VARCHAR(100) NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, code)
);

CREATE TABLE scale_reading (
    id                 UUID PRIMARY KEY,
    scale_id           UUID NOT NULL REFERENCES scale (id),
    gross_kg           NUMERIC(18, 3) NOT NULL,
    tare_kg            NUMERIC(18, 3) NOT NULL DEFAULT 0,
    net_kg             NUMERIC(18, 3) NOT NULL CHECK (net_kg > 0),
    stable             BOOLEAN NOT NULL,
    read_at            TIMESTAMPTZ NOT NULL,
    recorded_by        VARCHAR(100) NOT NULL,
    used_by            VARCHAR(100),
    used_at            TIMESTAMPTZ
);
CREATE INDEX scale_reading_scale_idx ON scale_reading (scale_id, read_at DESC);
