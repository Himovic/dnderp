-- Points of sale (shops): registers bound to a shop stock location, cash sessions (opening float, closing count,
-- variance validated by another user), tickets in dual units (weighed items) idempotent on the client reference
-- (offline terminals), daily sales posted at validation (Z).
CREATE TABLE register (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    code          VARCHAR(30) NOT NULL,
    name          VARCHAR(200) NOT NULL,
    location_id   UUID NOT NULL,
    customer_id   UUID NOT NULL,
    cash_account  VARCHAR(20) NOT NULL,
    cost_center   VARCHAR(40),
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (company_id, code)
);

CREATE TABLE session (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    register_id   UUID NOT NULL REFERENCES register (id),
    number        VARCHAR(40) NOT NULL,
    cashier       VARCHAR(100) NOT NULL,
    status        VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED', 'VALIDATED')),
    opened_at     TIMESTAMPTZ NOT NULL,
    opening_float NUMERIC(20, 2) NOT NULL DEFAULT 0,
    closed_at     TIMESTAMPTZ,
    counted_cash  NUMERIC(20, 2),
    expected_cash NUMERIC(20, 2),
    variance      NUMERIC(20, 2),
    variance_reason VARCHAR(1000),
    validated_by  VARCHAR(100),
    validated_at  TIMESTAMPTZ,
    entry_numbers VARCHAR(400),
    version       BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE UNIQUE INDEX session_open_idx ON session (register_id) WHERE status = 'OPEN';

CREATE TABLE ticket (
    id            UUID PRIMARY KEY,
    session_id    UUID NOT NULL REFERENCES session (id),
    number        VARCHAR(40) NOT NULL,
    sold_at       TIMESTAMPTZ NOT NULL,
    net           NUMERIC(20, 2) NOT NULL,
    vat           NUMERIC(20, 2) NOT NULL,
    gross         NUMERIC(20, 2) NOT NULL,
    cost          NUMERIC(20, 2) NOT NULL DEFAULT 0,
    payment       VARCHAR(10) NOT NULL CHECK (payment IN ('CASH', 'CARD')),
    client_ref    VARCHAR(80) UNIQUE,
    created_by    VARCHAR(100) NOT NULL
);
CREATE INDEX ticket_session_idx ON ticket (session_id);

CREATE TABLE ticket_line (
    id            UUID PRIMARY KEY,
    ticket_id     UUID NOT NULL REFERENCES ticket (id),
    item_id       UUID NOT NULL,
    lot_id        UUID NOT NULL,
    qty_primary   NUMERIC(18, 3) NOT NULL,
    qty_secondary NUMERIC(18, 3),
    unit_price    NUMERIC(18, 4) NOT NULL,
    net           NUMERIC(20, 2) NOT NULL,
    vat_code      VARCHAR(20) NOT NULL,
    vat           NUMERIC(20, 2) NOT NULL,
    revenue_account VARCHAR(20) NOT NULL,
    cost          NUMERIC(20, 2) NOT NULL DEFAULT 0,
    stock_account VARCHAR(20)
);
