-- Import files (dossiers d'importation): purchase order, incoterm, currency and banking domiciliation,
-- shipments, documents, customs clearance and landed costs allocated to the received lines.
CREATE TABLE incoterm (
    code   VARCHAR(3) PRIMARY KEY,
    label  VARCHAR(200) NOT NULL,
    freight_by_buyer BOOLEAN NOT NULL
);
INSERT INTO incoterm (code, label, freight_by_buyer) VALUES
 ('EXW', 'À l''usine', TRUE), ('FCA', 'Franco transporteur', TRUE), ('FOB', 'Franco à bord', TRUE),
 ('CFR', 'Coût et fret', FALSE), ('CIF', 'Coût, assurance et fret', FALSE), ('CPT', 'Port payé jusqu''à', FALSE),
 ('CIP', 'Port payé, assurance comprise, jusqu''à', FALSE), ('DAP', 'Rendu au lieu de destination', FALSE),
 ('DPU', 'Rendu au lieu de destination déchargé', FALSE), ('DDP', 'Rendu droits acquittés', FALSE);

CREATE TABLE import_file (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    number          VARCHAR(40) NOT NULL,
    po_id           UUID NOT NULL,
    supplier_id     UUID NOT NULL,
    incoterm        VARCHAR(3) NOT NULL REFERENCES incoterm (code),
    currency        VARCHAR(3) NOT NULL,
    invoice_amount_fx NUMERIC(20, 2) NOT NULL,
    payment_mode    VARCHAR(20) NOT NULL CHECK (payment_mode IN ('LETTER_OF_CREDIT', 'DOCUMENTARY_COLLECTION',
                                                                 'FREE_TRANSFER')),
    domiciliation_bank VARCHAR(120),
    domiciliation_number VARCHAR(60),
    domiciliation_date DATE,
    status          VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLEARED', 'CLOSED', 'CANCELLED')),
    rate_used       NUMERIC(20, 8),
    created_by      VARCHAR(100) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    closed_by       VARCHAR(100),
    closed_at       TIMESTAMPTZ,
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number),
    UNIQUE (po_id)
);

CREATE TABLE shipment (
    id            UUID PRIMARY KEY,
    file_id       UUID NOT NULL REFERENCES import_file (id),
    transport_mode VARCHAR(10) NOT NULL CHECK (transport_mode IN ('SEA', 'AIR', 'ROAD', 'RAIL')),
    bill_of_lading VARCHAR(60) NOT NULL,
    vessel        VARCHAR(120),
    port_loading  VARCHAR(120),
    port_discharge VARCHAR(120),
    containers    VARCHAR(500),
    etd           DATE,
    eta           DATE,
    arrived_at    DATE,
    created_at    TIMESTAMPTZ NOT NULL
);

-- Required documents per file (types are a parameter) and documents received
CREATE TABLE import_document (
    id          UUID PRIMARY KEY,
    file_id     UUID NOT NULL REFERENCES import_file (id),
    doc_type    VARCHAR(30) NOT NULL,
    reference   VARCHAR(100) NOT NULL,
    document_id UUID,
    received_at DATE NOT NULL,
    recorded_by VARCHAR(100) NOT NULL,
    UNIQUE (file_id, doc_type, reference)
);

CREATE TABLE customs_declaration (
    id             UUID PRIMARY KEY,
    file_id        UUID NOT NULL UNIQUE REFERENCES import_file (id),
    number         VARCHAR(60) NOT NULL,
    declaration_date DATE NOT NULL,
    customs_office VARCHAR(120),
    customs_value  NUMERIC(20, 2) NOT NULL,
    duties         NUMERIC(20, 2) NOT NULL DEFAULT 0,
    import_vat     NUMERIC(20, 2) NOT NULL DEFAULT 0,
    other_taxes    NUMERIC(20, 2) NOT NULL DEFAULT 0,
    broker_id      UUID,
    recorded_by    VARCHAR(100) NOT NULL,
    recorded_at    TIMESTAMPTZ NOT NULL
);

-- Landed costs (freight, insurance, duties, transit, port, exchange difference…) and their allocation
CREATE TABLE landed_cost (
    id          UUID PRIMARY KEY,
    file_id     UUID NOT NULL REFERENCES import_file (id),
    kind        VARCHAR(20) NOT NULL CHECK (kind IN ('FREIGHT', 'INSURANCE', 'DUTIES', 'OTHER_TAXES', 'TRANSIT',
                                                     'PORT', 'STORAGE', 'EXCHANGE', 'OTHER')),
    label       VARCHAR(300) NOT NULL,
    amount      NUMERIC(20, 2) NOT NULL,
    allocation_key VARCHAR(10) NOT NULL CHECK (allocation_key IN ('VALUE', 'WEIGHT', 'QUANTITY')),
    partner_id  UUID,
    counter_account VARCHAR(20) NOT NULL,
    reference   VARCHAR(100),
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE landed_cost_allocation (
    file_id      UUID NOT NULL REFERENCES import_file (id),
    landed_cost_id UUID NOT NULL REFERENCES landed_cost (id),
    po_line_id   UUID NOT NULL,
    item_id      UUID NOT NULL,
    base         NUMERIC(20, 3) NOT NULL,
    allocated    NUMERIC(20, 2) NOT NULL,
    PRIMARY KEY (landed_cost_id, po_line_id)
);
