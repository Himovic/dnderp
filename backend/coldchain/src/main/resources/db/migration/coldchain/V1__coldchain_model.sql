-- Cold chain: temperature sensors covering storage locations (cold rooms, docks) or vehicles, readings pushed by an
-- IoT gateway, excursions (confirmed beyond a tolerated duration) acknowledged by quality.
CREATE TABLE sensor (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    code             VARCHAR(40) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    kind             VARCHAR(10) NOT NULL CHECK (kind IN ('ROOM', 'DOCK', 'VEHICLE', 'DISPLAY')),
    min_temp         NUMERIC(7, 2),
    max_temp         NUMERIC(7, 2),
    interval_minutes INTEGER NOT NULL DEFAULT 15 CHECK (interval_minutes > 0),
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    last_value       NUMERIC(7, 2),
    last_read_at     TIMESTAMPTZ,
    offline_alert_at TIMESTAMPTZ,
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    CHECK (min_temp IS NOT NULL OR max_temp IS NOT NULL),
    UNIQUE (company_id, code)
);

CREATE TABLE sensor_location (
    sensor_id        UUID NOT NULL REFERENCES sensor (id),
    location_id      UUID NOT NULL,
    PRIMARY KEY (sensor_id, location_id)
);
CREATE INDEX sensor_location_location_idx ON sensor_location (location_id);

CREATE TABLE reading (
    id               UUID PRIMARY KEY,
    sensor_id        UUID NOT NULL REFERENCES sensor (id),
    value            NUMERIC(7, 2) NOT NULL,
    read_at          TIMESTAMPTZ NOT NULL,
    in_range         BOOLEAN NOT NULL,
    recorded_by      VARCHAR(100) NOT NULL
);
CREATE INDEX reading_sensor_idx ON reading (sensor_id, read_at DESC);

CREATE TABLE excursion (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    sensor_id        UUID NOT NULL REFERENCES sensor (id),
    started_at       TIMESTAMPTZ NOT NULL,
    ended_at         TIMESTAMPTZ,
    peak_value       NUMERIC(7, 2) NOT NULL,
    status           VARCHAR(12) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'CONFIRMED', 'SHORT', 'ACKNOWLEDGED')),
    confirmed_at     TIMESTAMPTZ,
    nonconformity_id UUID,
    lots_blocked     INTEGER NOT NULL DEFAULT 0,
    decision         VARCHAR(14) CHECK (decision IN ('PRODUCT_SAFE', 'PRODUCT_AT_RISK')),
    comment          VARCHAR(2000),
    acknowledged_by  VARCHAR(100),
    acknowledged_at  TIMESTAMPTZ,
    UNIQUE (company_id, number)
);
CREATE INDEX excursion_open_idx ON excursion (sensor_id) WHERE ended_at IS NULL;
CREATE INDEX excursion_status_idx ON excursion (company_id, status, started_at DESC);

CREATE TABLE excursion_lot (
    excursion_id     UUID NOT NULL REFERENCES excursion (id),
    lot_id           UUID NOT NULL,
    lot_number       VARCHAR(60) NOT NULL,
    location_id      UUID NOT NULL,
    PRIMARY KEY (excursion_id, lot_id, location_id)
);
