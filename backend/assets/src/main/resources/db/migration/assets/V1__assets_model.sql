-- Fixed assets: categories (accounts, method, useful life), register, depreciation schedule,
-- transfers and physical inventory campaigns.
CREATE TABLE asset_category (
    code                 VARCHAR(30) PRIMARY KEY,
    label_fr             VARCHAR(200) NOT NULL,
    label_ar             VARCHAR(200),
    asset_account        VARCHAR(20) NOT NULL,
    depreciation_account VARCHAR(20) NOT NULL,
    method               VARCHAR(10) NOT NULL CHECK (method IN ('LINEAR', 'DECLINING', 'NONE')),
    useful_life_months   INT NOT NULL CHECK (useful_life_months >= 0),
    declining_coefficient NUMERIC(5, 2),
    active               BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE asset (
    id                 UUID PRIMARY KEY,
    company_id         UUID NOT NULL,
    code               VARCHAR(40) NOT NULL,
    label              VARCHAR(300) NOT NULL,
    category_code      VARCHAR(30) NOT NULL REFERENCES asset_category (code),
    site_id            UUID,
    location_label     VARCHAR(200),
    cost_center        VARCHAR(40),
    barcode            VARCHAR(60),
    acquisition_date   DATE NOT NULL,
    in_service_date    DATE NOT NULL,
    acquisition_cost   NUMERIC(20, 2) NOT NULL CHECK (acquisition_cost > 0),
    residual_value     NUMERIC(20, 2) NOT NULL DEFAULT 0,
    method             VARCHAR(10) NOT NULL,
    useful_life_months INT NOT NULL,
    declining_coefficient NUMERIC(5, 2),
    supplier_id        UUID,
    invoice_reference  VARCHAR(100),
    status             VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'DISPOSED')),
    disposal_date      DATE,
    disposal_proceeds  NUMERIC(20, 2),
    disposal_reason    VARCHAR(500),
    disposal_buyer_id  UUID,
    disposal_requested_by VARCHAR(100),
    created_by         VARCHAR(100) NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL,
    validated_by       VARCHAR(100),
    validated_at       TIMESTAMPTZ,
    version            BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);
CREATE INDEX asset_company_status_idx ON asset (company_id, status);
CREATE UNIQUE INDEX asset_barcode_idx ON asset (company_id, barcode) WHERE barcode IS NOT NULL;

CREATE TABLE depreciation_line (
    asset_id      UUID NOT NULL REFERENCES asset (id),
    period_end    DATE NOT NULL,
    amount        NUMERIC(20, 2) NOT NULL,
    accumulated   NUMERIC(20, 2) NOT NULL,
    net_book_value NUMERIC(20, 2) NOT NULL,
    entry_number  VARCHAR(40),
    PRIMARY KEY (asset_id, period_end)
);
CREATE INDEX depreciation_line_pending_idx ON depreciation_line (period_end) WHERE entry_number IS NULL;

CREATE TABLE asset_movement (
    id          UUID PRIMARY KEY,
    asset_id    UUID NOT NULL REFERENCES asset (id),
    moved_at    DATE NOT NULL,
    from_site   UUID,
    to_site     UUID,
    from_location VARCHAR(200),
    to_location VARCHAR(200),
    cost_center VARCHAR(40),
    moved_by    VARCHAR(100) NOT NULL
);

CREATE TABLE inventory_campaign (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    label       VARCHAR(200) NOT NULL,
    site_id     UUID,
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    opened_by   VARCHAR(100) NOT NULL,
    opened_at   TIMESTAMPTZ NOT NULL,
    closed_by   VARCHAR(100),
    closed_at   TIMESTAMPTZ
);

CREATE TABLE inventory_count (
    campaign_id UUID NOT NULL REFERENCES inventory_campaign (id),
    asset_id    UUID NOT NULL REFERENCES asset (id),
    location_label VARCHAR(200),
    scanned_by  VARCHAR(100) NOT NULL,
    scanned_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (campaign_id, asset_id)
);

INSERT INTO asset_category (code, label_fr, label_ar, asset_account, depreciation_account, method,
                            useful_life_months, declining_coefficient) VALUES
 ('LAND', 'Terrains', 'أراضي', '211', '2813', 'NONE', 0, NULL),
 ('BUILDINGS', 'Constructions', 'مباني', '213', '2813', 'LINEAR', 240, NULL),
 ('COLD_ROOMS', 'Chambres froides et installations frigorifiques', 'غرف التبريد', '215', '2815', 'LINEAR', 180, NULL),
 ('MACHINERY', 'Matériel et outillage de production', 'معدات الإنتاج', '215', '2815', 'DECLINING', 120, 2.5),
 ('VEHICLES', 'Matériel de transport (camions frigorifiques)', 'معدات النقل', '2182', '28182', 'LINEAR', 60, NULL),
 ('IT', 'Matériel informatique', 'معدات الإعلام الآلي', '2183', '28183', 'LINEAR', 36, NULL);
