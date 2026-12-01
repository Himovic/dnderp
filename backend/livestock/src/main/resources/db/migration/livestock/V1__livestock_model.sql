-- Live animal trading and slaughter: pens, identified animals (ear tag) with their cost, weighings, veterinary
-- inspections, mortality, live sales and slaughter batches creating carcass lots in stock (carcass yield).
CREATE TABLE pen (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    code         VARCHAR(30) NOT NULL,
    name         VARCHAR(200) NOT NULL,
    capacity     INTEGER NOT NULL CHECK (capacity > 0),
    UNIQUE (company_id, code)
);

CREATE TABLE purchase (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    number       VARCHAR(40) NOT NULL,
    supplier_id  UUID NOT NULL,
    purchase_date DATE NOT NULL,
    price_per_kg NUMERIC(14, 4) NOT NULL,
    head_count   INTEGER NOT NULL,
    live_weight  NUMERIC(18, 3) NOT NULL,
    value        NUMERIC(20, 2) NOT NULL,
    health_certificate VARCHAR(100) NOT NULL,
    entry_number VARCHAR(40),
    created_by   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, number)
);

CREATE TABLE animal (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    tag          VARCHAR(40) NOT NULL,
    species      VARCHAR(10) NOT NULL CHECK (species IN ('BOVINE', 'OVINE', 'CAPRINE')),
    sex          VARCHAR(1) CHECK (sex IN ('M', 'F')),
    breed        VARCHAR(60),
    origin       VARCHAR(200),
    purchase_id  UUID REFERENCES purchase (id),
    pen_id       UUID REFERENCES pen (id),
    entry_date   DATE NOT NULL,
    entry_weight NUMERIC(10, 2) NOT NULL,
    last_weight  NUMERIC(10, 2) NOT NULL,
    cost         NUMERIC(20, 2) NOT NULL,
    status       VARCHAR(12) NOT NULL DEFAULT 'IN_PEN' CHECK (status IN ('IN_PEN', 'SOLD', 'SLAUGHTERED', 'DEAD')),
    exit_date    DATE,
    exit_ref     VARCHAR(100),
    version      BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, tag)
);
CREATE INDEX animal_status_idx ON animal (company_id, status, pen_id);

CREATE TABLE animal_event (
    id           UUID PRIMARY KEY,
    animal_id    UUID NOT NULL REFERENCES animal (id),
    kind         VARCHAR(12) NOT NULL CHECK (kind IN ('WEIGHING', 'INSPECTION', 'TREATMENT', 'MOVE', 'DEATH')),
    at           TIMESTAMPTZ NOT NULL,
    weight       NUMERIC(10, 2),
    result       VARCHAR(10) CHECK (result IN ('FIT', 'UNFIT')),
    notes        VARCHAR(1000),
    withdrawal_until DATE,
    recorded_by  VARCHAR(100) NOT NULL
);
CREATE INDEX animal_event_idx ON animal_event (animal_id, kind, at);

CREATE TABLE slaughter (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    number       VARCHAR(40) NOT NULL,
    slaughter_date DATE NOT NULL,
    carcass_item_id UUID NOT NULL,
    head_count   INTEGER NOT NULL,
    live_weight  NUMERIC(18, 3) NOT NULL,
    carcass_weight NUMERIC(18, 3) NOT NULL,
    yield_pct    NUMERIC(7, 3) NOT NULL,
    value        NUMERIC(20, 2) NOT NULL,
    lot_id       UUID NOT NULL,
    lot_number   VARCHAR(60) NOT NULL,
    created_by   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, number)
);

CREATE TABLE slaughter_line (
    slaughter_id UUID NOT NULL REFERENCES slaughter (id),
    animal_id    UUID NOT NULL REFERENCES animal (id),
    carcass_weight NUMERIC(10, 2) NOT NULL,
    PRIMARY KEY (slaughter_id, animal_id)
);

CREATE TABLE sale (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    number       VARCHAR(40) NOT NULL,
    customer_id  UUID NOT NULL,
    sale_date    DATE NOT NULL,
    head_count   INTEGER NOT NULL,
    live_weight  NUMERIC(18, 3) NOT NULL,
    price_per_kg NUMERIC(14, 4) NOT NULL,
    net          NUMERIC(20, 2) NOT NULL,
    vat          NUMERIC(20, 2) NOT NULL,
    cost         NUMERIC(20, 2) NOT NULL,
    entry_number VARCHAR(40),
    created_by   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, number)
);
