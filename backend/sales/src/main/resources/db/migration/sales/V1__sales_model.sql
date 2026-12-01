-- Order-to-cash: dated price lists, discount grid and promotions, orders with credit control and system
-- allocation, deliveries with proof of delivery, invoices matched to deliveries, credit notes, collections.

CREATE TABLE price_list (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    code         VARCHAR(30) NOT NULL,
    name         VARCHAR(200) NOT NULL,
    price_group  VARCHAR(30),
    customer_id  UUID,
    currency     VARCHAR(3) NOT NULL DEFAULT 'DZD',
    valid_from   DATE NOT NULL,
    valid_to     DATE,
    status       VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'CLOSED')),
    created_by   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    approved_by  VARCHAR(100),
    approved_at  TIMESTAMPTZ,
    version      BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);

CREATE TABLE price (
    price_list_id UUID NOT NULL REFERENCES price_list (id),
    item_id       UUID NOT NULL,
    unit_price    NUMERIC(18, 4) NOT NULL CHECK (unit_price >= 0),
    price_basis   VARCHAR(10) NOT NULL DEFAULT 'PRIMARY' CHECK (price_basis IN ('PRIMARY', 'SECONDARY')),
    PRIMARY KEY (price_list_id, item_id)
);

-- Discount grid (barème): maximum discount granted without approval, per price group and/or item
CREATE TABLE discount_rule (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    price_group  VARCHAR(30),
    item_id      UUID,
    max_pct      NUMERIC(7, 3) NOT NULL CHECK (max_pct >= 0 AND max_pct <= 100),
    valid_from   DATE NOT NULL,
    valid_to     DATE,
    created_by   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL
);
CREATE INDEX discount_rule_company_idx ON discount_rule (company_id);

CREATE TABLE promotion (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    code         VARCHAR(30) NOT NULL,
    label        VARCHAR(200) NOT NULL,
    item_id      UUID NOT NULL,
    pct          NUMERIC(7, 3) NOT NULL CHECK (pct > 0 AND pct <= 100),
    valid_from   DATE NOT NULL,
    valid_to     DATE NOT NULL,
    created_by   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, code)
);

CREATE TABLE sales_order (
    id                 UUID PRIMARY KEY,
    company_id         UUID NOT NULL,
    number             VARCHAR(40) NOT NULL,
    customer_id        UUID NOT NULL,
    channel            VARCHAR(20) NOT NULL DEFAULT 'DIRECT',
    status             VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'DISCOUNT_PENDING',
                         'CREDIT_BLOCKED', 'CONFIRMED', 'PARTIALLY_DELIVERED', 'DELIVERED', 'INVOICED', 'CANCELLED')),
    order_date         DATE NOT NULL,
    requested_date     DATE,
    delivery_address   VARCHAR(500),
    cost_center        VARCHAR(40),
    customer_reference VARCHAR(100),
    total_net          NUMERIC(20, 2) NOT NULL DEFAULT 0,
    total_vat          NUMERIC(20, 2) NOT NULL DEFAULT 0,
    total_gross        NUMERIC(20, 2) NOT NULL DEFAULT 0,
    block_reason       VARCHAR(500),
    discount_approved_by VARCHAR(100),
    credit_released_by VARCHAR(100),
    credit_release_reason VARCHAR(1000),
    created_by         VARCHAR(100) NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL,
    confirmed_at       TIMESTAMPTZ,
    version            BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX sales_order_customer_idx ON sales_order (company_id, customer_id, status);
CREATE INDEX sales_order_status_idx ON sales_order (company_id, status, order_date);

CREATE TABLE order_line (
    id                 UUID PRIMARY KEY,
    order_id           UUID NOT NULL REFERENCES sales_order (id),
    line_no            INTEGER NOT NULL,
    item_id            UUID NOT NULL,
    qty_primary        NUMERIC(18, 3) NOT NULL CHECK (qty_primary > 0),
    qty_secondary      NUMERIC(18, 3),
    list_price         NUMERIC(18, 4) NOT NULL,
    unit_price         NUMERIC(18, 4) NOT NULL,
    price_basis        VARCHAR(10) NOT NULL,
    discount_pct       NUMERIC(7, 3) NOT NULL DEFAULT 0,
    promotion_code     VARCHAR(30),
    vat_code           VARCHAR(20) NOT NULL,
    net                NUMERIC(20, 2) NOT NULL,
    allocated_primary  NUMERIC(18, 3) NOT NULL DEFAULT 0,
    delivered_primary  NUMERIC(18, 3) NOT NULL DEFAULT 0,
    delivered_secondary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    invoiced_primary   NUMERIC(18, 3) NOT NULL DEFAULT 0,
    UNIQUE (order_id, line_no)
);

-- One pick list per allocation run of an order (the remainder is a back-order)
CREATE TABLE allocation (
    id            UUID PRIMARY KEY,
    order_id      UUID NOT NULL REFERENCES sales_order (id),
    pick_list_id  UUID NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL
);

CREATE TABLE delivery (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    order_id      UUID NOT NULL REFERENCES sales_order (id),
    customer_id   UUID NOT NULL,
    pick_list_id  UUID NOT NULL UNIQUE,
    status        VARCHAR(12) NOT NULL DEFAULT 'SHIPPED' CHECK (status IN ('SHIPPED', 'DELIVERED', 'INVOICED')),
    shipped_at    TIMESTAMPTZ NOT NULL,
    cost_value    NUMERIC(20, 2) NOT NULL DEFAULT 0,
    pod_signed_by VARCHAR(200),
    pod_recorded_by VARCHAR(100),
    pod_at        TIMESTAMPTZ,
    pod_remarks   VARCHAR(1000),
    trip_id       UUID,
    UNIQUE (company_id, number)
);
CREATE INDEX delivery_order_idx ON delivery (order_id);

CREATE TABLE delivery_line (
    id            UUID PRIMARY KEY,
    delivery_id   UUID NOT NULL REFERENCES delivery (id),
    order_line_id UUID NOT NULL REFERENCES order_line (id),
    item_id       UUID NOT NULL,
    lot_id        UUID,
    lot_number    VARCHAR(60),
    qty_primary   NUMERIC(18, 3) NOT NULL,
    qty_secondary NUMERIC(18, 3),
    accepted_primary NUMERIC(18, 3),
    invoiced      BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE invoice (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    customer_id   UUID NOT NULL,
    order_id      UUID NOT NULL REFERENCES sales_order (id),
    invoice_date  DATE NOT NULL,
    due_date      DATE NOT NULL,
    net           NUMERIC(20, 2) NOT NULL,
    vat           NUMERIC(20, 2) NOT NULL,
    stamp         NUMERIC(20, 2) NOT NULL DEFAULT 0,
    gross         NUMERIC(20, 2) NOT NULL,
    credited      NUMERIC(20, 2) NOT NULL DEFAULT 0,
    paid          NUMERIC(20, 2) NOT NULL DEFAULT 0,
    status        VARCHAR(16) NOT NULL DEFAULT 'POSTED' CHECK (status IN ('POSTED', 'PARTIALLY_PAID', 'PAID', 'CREDITED')),
    entry_number  VARCHAR(40),
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    version       BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX invoice_customer_idx ON invoice (company_id, customer_id, due_date);

CREATE TABLE invoice_line (
    id               UUID PRIMARY KEY,
    invoice_id       UUID NOT NULL REFERENCES invoice (id),
    delivery_line_id UUID NOT NULL REFERENCES delivery_line (id),
    order_line_id    UUID NOT NULL REFERENCES order_line (id),
    item_id          UUID NOT NULL,
    qty_primary      NUMERIC(18, 3) NOT NULL,
    qty_secondary    NUMERIC(18, 3),
    unit_price       NUMERIC(18, 4) NOT NULL,
    discount_pct     NUMERIC(7, 3) NOT NULL,
    net              NUMERIC(20, 2) NOT NULL,
    vat_code         VARCHAR(20) NOT NULL,
    vat              NUMERIC(20, 2) NOT NULL,
    revenue_account  VARCHAR(20) NOT NULL
);

CREATE TABLE credit_note (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40),
    invoice_id    UUID NOT NULL REFERENCES invoice (id),
    customer_id   UUID NOT NULL,
    reason        VARCHAR(1000) NOT NULL,
    status        VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'VALIDATED', 'REJECTED')),
    net           NUMERIC(20, 2) NOT NULL,
    vat           NUMERIC(20, 2) NOT NULL,
    gross         NUMERIC(20, 2) NOT NULL,
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    validated_by  VARCHAR(100),
    validated_at  TIMESTAMPTZ,
    entry_number  VARCHAR(40),
    version       BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE credit_note_line (
    id              UUID PRIMARY KEY,
    credit_note_id  UUID NOT NULL REFERENCES credit_note (id),
    invoice_line_id UUID NOT NULL REFERENCES invoice_line (id),
    qty_primary     NUMERIC(18, 3) NOT NULL,
    net             NUMERIC(20, 2) NOT NULL,
    vat             NUMERIC(20, 2) NOT NULL
);

CREATE TABLE customer_receipt (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    customer_id   UUID NOT NULL,
    receipt_date  DATE NOT NULL,
    amount        NUMERIC(20, 2) NOT NULL CHECK (amount > 0),
    method        VARCHAR(10) NOT NULL CHECK (method IN ('TRANSFER', 'CHEQUE', 'CASH', 'CARD')),
    bank_account  VARCHAR(20) NOT NULL,
    reference     VARCHAR(100),
    stamp         NUMERIC(20, 2) NOT NULL DEFAULT 0,
    entry_number  VARCHAR(40),
    lettering     VARCHAR(40),
    created_by    VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, number)
);

CREATE TABLE dunning (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    invoice_id    UUID NOT NULL REFERENCES invoice (id),
    level         INTEGER NOT NULL,
    kind          VARCHAR(12) NOT NULL CHECK (kind IN ('PREVENTIVE', 'CURATIVE')),
    sent_at       TIMESTAMPTZ NOT NULL,
    UNIQUE (invoice_id, kind, level)
);
