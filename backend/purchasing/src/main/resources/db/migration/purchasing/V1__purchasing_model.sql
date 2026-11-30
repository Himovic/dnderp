-- Procure-to-Pay: requisitions, consultations, contracts, purchase orders, receipts, supplier invoices,
-- price history, supplier evaluations. Quantities are dual (primary unit + real weight).

-- Account determination for receipts (stock or expense account): item account category, then item type
CREATE TABLE account_determination (
    determination_key VARCHAR(40) PRIMARY KEY,
    receipt_account   VARCHAR(20) NOT NULL,
    label             VARCHAR(200)
);
INSERT INTO account_determination (determination_key, receipt_account, label) VALUES
 ('RAW_MATERIAL', '31', 'Matières premières'), ('CARCASS', '31', 'Carcasses achetées'),
 ('LIVESTOCK', '31', 'Bétail acheté pour abattage'), ('CUT', '30', 'Découpes achetées pour revente'),
 ('FINISHED', '30', 'Marchandises'), ('BY_PRODUCT', '30', 'Sous-produits achetés'),
 ('PACKAGING', '326', 'Emballages'), ('SPARE_PART', '31', 'Pièces de rechange (fournitures)'),
 ('CONSUMABLE', '31', 'Consommables (fournitures)'), ('SERVICE', '604', 'Prestations de services'),
 ('MATIERE', '31', 'Catégorie comptable : matières'), ('PRODUIT', '30', 'Catégorie comptable : produits'),
 ('SOUSPRODUIT', '30', 'Catégorie comptable : sous-produits'), ('EMBALLAGE', '326', 'Catégorie comptable : emballages'),
 ('DEFAULT', '602', 'Autres approvisionnements');

CREATE TABLE requisition (
    id            UUID PRIMARY KEY,
    company_id    UUID NOT NULL,
    number        VARCHAR(40) NOT NULL,
    requester     VARCHAR(100) NOT NULL,
    cost_center   VARCHAR(40) NOT NULL,
    needed_by     DATE,
    description   VARCHAR(500) NOT NULL,
    justification VARCHAR(2000) NOT NULL,
    status        VARCHAR(12) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED', 'ORDERED', 'CANCELLED')),
    estimated_total NUMERIC(20, 2) NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL,
    submitted_at  TIMESTAMPTZ,
    approved_at   TIMESTAMPTZ,
    version       BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX requisition_status_idx ON requisition (company_id, status);

CREATE TABLE requisition_line (
    id             UUID PRIMARY KEY,
    requisition_id UUID NOT NULL REFERENCES requisition (id),
    line_no        INT NOT NULL,
    item_id        UUID NOT NULL,
    description    VARCHAR(500),
    specifications VARCHAR(2000),
    qty_primary    NUMERIC(18, 3) NOT NULL CHECK (qty_primary > 0),
    qty_secondary  NUMERIC(18, 3),
    estimated_price NUMERIC(20, 4) NOT NULL CHECK (estimated_price >= 0),
    UNIQUE (requisition_id, line_no)
);

-- Consultations (RFQ) and supplier quotes
CREATE TABLE rfq (
    id             UUID PRIMARY KEY,
    company_id     UUID NOT NULL,
    number         VARCHAR(40) NOT NULL,
    requisition_id UUID NOT NULL REFERENCES requisition (id),
    deadline       DATE,
    status         VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'AWARDED', 'CANCELLED')),
    buyer          VARCHAR(100) NOT NULL,
    awarded_quote_id UUID,
    decision_reason VARCHAR(2000),
    created_at     TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, number)
);

CREATE TABLE rfq_quote (
    id             UUID PRIMARY KEY,
    rfq_id         UUID NOT NULL REFERENCES rfq (id),
    supplier_id    UUID NOT NULL,
    supplier_reference VARCHAR(100),
    received_at    DATE NOT NULL,
    delivery_days  INT,
    valid_until    DATE,
    total          NUMERIC(20, 2) NOT NULL,
    document_id    UUID,
    no_conflict_declared_by VARCHAR(100) NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    UNIQUE (rfq_id, supplier_id)
);

CREATE TABLE rfq_quote_line (
    quote_id       UUID NOT NULL REFERENCES rfq_quote (id),
    requisition_line_id UUID NOT NULL REFERENCES requisition_line (id),
    unit_price     NUMERIC(20, 4) NOT NULL CHECK (unit_price >= 0),
    PRIMARY KEY (quote_id, requisition_line_id)
);

-- Framework contracts and negotiated conditions
CREATE TABLE contract (
    id           UUID PRIMARY KEY,
    company_id   UUID NOT NULL,
    number       VARCHAR(40) NOT NULL,
    supplier_id  UUID NOT NULL,
    title        VARCHAR(300) NOT NULL,
    valid_from   DATE NOT NULL,
    valid_to     DATE NOT NULL,
    status       VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'EXPIRED', 'TERMINATED')),
    terms        VARCHAR(4000),
    alert_days   INT NOT NULL DEFAULT 30,
    created_by   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    validated_by VARCHAR(100),
    UNIQUE (company_id, number),
    CHECK (valid_to >= valid_from)
);

CREATE TABLE contract_price (
    contract_id  UUID NOT NULL REFERENCES contract (id),
    item_id      UUID NOT NULL,
    unit_price   NUMERIC(20, 4) NOT NULL,
    discount_pct NUMERIC(6, 3) NOT NULL DEFAULT 0,
    min_qty      NUMERIC(18, 3) NOT NULL DEFAULT 0,
    PRIMARY KEY (contract_id, item_id, min_qty)
);

-- Purchase orders (immutable once issued; amendments create a new revision)
CREATE TABLE purchase_order (
    id             UUID PRIMARY KEY,
    company_id     UUID NOT NULL,
    number         VARCHAR(40) NOT NULL,
    revision       INT NOT NULL DEFAULT 0,
    supplier_id    UUID NOT NULL,
    requisition_id UUID NOT NULL REFERENCES requisition (id),
    rfq_id         UUID REFERENCES rfq (id),
    contract_id    UUID REFERENCES contract (id),
    currency       VARCHAR(3) NOT NULL DEFAULT 'DZD',
    order_date     DATE NOT NULL,
    expected_date  DATE,
    status         VARCHAR(20) NOT NULL DEFAULT 'ISSUED'
        CHECK (status IN ('ISSUED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CLOSED', 'CANCELLED')),
    total_net      NUMERIC(20, 2) NOT NULL,
    buyer          VARCHAR(100) NOT NULL,
    supplier_confirmed_at TIMESTAMPTZ,
    created_at     TIMESTAMPTZ NOT NULL,
    version        BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX purchase_order_supplier_idx ON purchase_order (supplier_id, status);

CREATE TABLE po_line (
    id                 UUID PRIMARY KEY,
    po_id              UUID NOT NULL REFERENCES purchase_order (id),
    line_no            INT NOT NULL,
    requisition_line_id UUID REFERENCES requisition_line (id),
    item_id            UUID NOT NULL,
    description        VARCHAR(500),
    qty_primary        NUMERIC(18, 3) NOT NULL CHECK (qty_primary > 0),
    qty_secondary      NUMERIC(18, 3),
    unit_price         NUMERIC(20, 4) NOT NULL,
    price_basis        VARCHAR(10) NOT NULL DEFAULT 'PRIMARY' CHECK (price_basis IN ('PRIMARY', 'SECONDARY')),
    vat_code           VARCHAR(20) NOT NULL,
    receipt_account    VARCHAR(20) NOT NULL,
    received_primary   NUMERIC(18, 3) NOT NULL DEFAULT 0,
    received_secondary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    accepted_primary   NUMERIC(18, 3) NOT NULL DEFAULT 0,
    accepted_secondary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    invoiced_primary   NUMERIC(18, 3) NOT NULL DEFAULT 0,
    invoiced_secondary NUMERIC(18, 3) NOT NULL DEFAULT 0,
    UNIQUE (po_id, line_no)
);

-- Goods receipts (bon de réception) with quality status per line
CREATE TABLE receipt (
    id             UUID PRIMARY KEY,
    company_id     UUID NOT NULL,
    number         VARCHAR(40) NOT NULL,
    po_id          UUID NOT NULL REFERENCES purchase_order (id),
    delivered_at   TIMESTAMPTZ NOT NULL,
    recorded_at    TIMESTAMPTZ NOT NULL,
    receiver       VARCHAR(100) NOT NULL,
    delivery_note  VARCHAR(100),
    late_warning   VARCHAR(300),
    entry_number   VARCHAR(40),
    UNIQUE (company_id, number)
);

CREATE TABLE receipt_line (
    id             UUID PRIMARY KEY,
    receipt_id     UUID NOT NULL REFERENCES receipt (id),
    po_line_id     UUID NOT NULL REFERENCES po_line (id),
    qty_primary    NUMERIC(18, 3) NOT NULL CHECK (qty_primary > 0),
    qty_secondary  NUMERIC(18, 3),
    lot_number     VARCHAR(60),
    expiry_date    DATE,
    location_id    UUID,
    quality_status VARCHAR(12) NOT NULL CHECK (quality_status IN ('ACCEPTED', 'QUARANTINE', 'REJECTED')),
    quality_decided_by VARCHAR(100),
    quality_note   VARCHAR(1000),
    value          NUMERIC(20, 2) NOT NULL
);

-- Supplier invoices and credit notes (three-way match, BAP)
CREATE TABLE supplier_invoice (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    kind             VARCHAR(12) NOT NULL DEFAULT 'INVOICE' CHECK (kind IN ('INVOICE', 'CREDIT_NOTE')),
    credited_invoice_id UUID REFERENCES supplier_invoice (id),
    supplier_id      UUID NOT NULL,
    supplier_number  VARCHAR(60) NOT NULL,
    po_id            UUID NOT NULL REFERENCES purchase_order (id),
    invoice_date     DATE NOT NULL,
    due_date         DATE NOT NULL,
    net              NUMERIC(20, 2) NOT NULL,
    vat              NUMERIC(20, 2) NOT NULL,
    gross            NUMERIC(20, 2) NOT NULL,
    received_value   NUMERIC(20, 2) NOT NULL,
    max_deviation_pct NUMERIC(9, 3) NOT NULL,
    match_status     VARCHAR(12) NOT NULL CHECK (match_status IN ('MATCHED', 'EXCEPTION')),
    match_details    VARCHAR(4000),
    status           VARCHAR(12) NOT NULL DEFAULT 'RECORDED'
        CHECK (status IN ('RECORDED', 'APPROVED', 'CANCELLED')),
    exception_approved_by VARCHAR(100),
    exception_reason VARCHAR(2000),
    recorded_by      VARCHAR(100) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL,
    bap_by           VARCHAR(100),
    bap_at           TIMESTAMPTZ,
    entry_number     VARCHAR(40),
    document_id      UUID,
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number),
    UNIQUE (supplier_id, supplier_number, kind)
);

CREATE TABLE supplier_invoice_line (
    invoice_id     UUID NOT NULL REFERENCES supplier_invoice (id),
    po_line_id     UUID NOT NULL REFERENCES po_line (id),
    qty_primary    NUMERIC(18, 3) NOT NULL,
    qty_secondary  NUMERIC(18, 3),
    unit_price     NUMERIC(20, 4) NOT NULL,
    net            NUMERIC(20, 2) NOT NULL,
    vat            NUMERIC(20, 2) NOT NULL,
    received_value NUMERIC(20, 2) NOT NULL,
    deviation_pct  NUMERIC(9, 3) NOT NULL,
    PRIMARY KEY (invoice_id, po_line_id)
);

-- Price history (orders, contracts, invoices)
CREATE TABLE price_history (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    item_id     UUID NOT NULL,
    supplier_id UUID NOT NULL,
    price_date  DATE NOT NULL,
    unit_price  NUMERIC(20, 4) NOT NULL,
    currency    VARCHAR(3) NOT NULL DEFAULT 'DZD',
    source      VARCHAR(20) NOT NULL,
    reference   VARCHAR(60)
);
CREATE INDEX price_history_item_idx ON price_history (company_id, item_id, price_date DESC);

-- Supplier evaluations (computed criteria + manual criteria)
CREATE TABLE supplier_evaluation (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    supplier_id     UUID NOT NULL,
    period_from     DATE NOT NULL,
    period_to       DATE NOT NULL,
    on_time_pct     NUMERIC(6, 2),
    quantity_pct    NUMERIC(6, 2),
    quality_pct     NUMERIC(6, 2),
    invoice_pct     NUMERIC(6, 2),
    manual_score    NUMERIC(6, 2),
    score           NUMERIC(6, 2) NOT NULL,
    grade           VARCHAR(2) NOT NULL,
    comment         VARCHAR(2000),
    evaluated_by    VARCHAR(100) NOT NULL,
    evaluated_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX supplier_evaluation_idx ON supplier_evaluation (supplier_id, period_to DESC);
