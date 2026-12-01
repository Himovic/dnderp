-- Delivery logistics: vehicles (refrigerated with a temperature range), drivers, trips grouping delivery notes
-- in a stop order, proof of delivery at each stop, temperature readings (cold chain) and trip cost.
CREATE TABLE vehicle (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    code          VARCHAR(30) NOT NULL,
    plate         VARCHAR(30) NOT NULL,
    capacity_kg   NUMERIC(12, 2),
    refrigerated  BOOLEAN NOT NULL DEFAULT TRUE,
    temp_min      NUMERIC(6, 2),
    temp_max      NUMERIC(6, 2),
    cost_per_km   NUMERIC(12, 2) NOT NULL DEFAULT 0,
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (company_id, code)
);

CREATE TABLE driver (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    code          VARCHAR(30) NOT NULL,
    name          VARCHAR(200) NOT NULL,
    license       VARCHAR(60),
    phone         VARCHAR(40),
    username      VARCHAR(100),
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (company_id, code)
);

CREATE TABLE trip (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    trip_date     DATE NOT NULL,
    vehicle_id    UUID NOT NULL REFERENCES vehicle (id),
    driver_id     UUID NOT NULL REFERENCES driver (id),
    status        VARCHAR(12) NOT NULL DEFAULT 'PLANNED' CHECK (status IN ('PLANNED', 'IN_PROGRESS', 'CLOSED')),
    departed_at   TIMESTAMPTZ,
    returned_at   TIMESTAMPTZ,
    km            NUMERIC(10, 1),
    cost          NUMERIC(20, 2),
    excursion_ack_by VARCHAR(100),
    excursion_ack_reason VARCHAR(1000),
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    version       BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX trip_date_idx ON trip (company_id, trip_date);

CREATE TABLE trip_stop (
    id            UUID PRIMARY KEY,
    trip_id       UUID NOT NULL REFERENCES trip (id),
    seq           INTEGER NOT NULL,
    delivery_id   UUID NOT NULL UNIQUE,
    delivery_number VARCHAR(40) NOT NULL,
    customer_name VARCHAR(300),
    address       VARCHAR(500),
    status        VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'DELIVERED', 'FAILED')),
    done_at       TIMESTAMPTZ,
    remarks       VARCHAR(1000),
    UNIQUE (trip_id, seq)
);

CREATE TABLE temperature_reading (
    id            UUID PRIMARY KEY,
    trip_id       UUID NOT NULL REFERENCES trip (id),
    read_at       TIMESTAMPTZ NOT NULL,
    temperature   NUMERIC(6, 2) NOT NULL,
    out_of_range  BOOLEAN NOT NULL,
    recorded_by   VARCHAR(100) NOT NULL
);
CREATE INDEX temperature_trip_idx ON temperature_reading (trip_id, read_at);
