-- Master data model (generic, multi-company, unlimited depth and volumes).
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;

-- Units of measure and conversions (global or item-specific)
CREATE TABLE uom (
    id          UUID PRIMARY KEY,
    code        VARCHAR(20) NOT NULL UNIQUE,
    name_fr     VARCHAR(100) NOT NULL,
    name_ar     VARCHAR(100),
    name_en     VARCHAR(100),
    kind        VARCHAR(10) NOT NULL CHECK (kind IN ('COUNT', 'WEIGHT', 'VOLUME', 'LENGTH', 'TIME')),
    decimals    INT NOT NULL DEFAULT 3,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE uom_conversion (
    id          UUID PRIMARY KEY,
    from_uom    VARCHAR(20) NOT NULL REFERENCES uom (code),
    to_uom      VARCHAR(20) NOT NULL REFERENCES uom (code),
    factor      NUMERIC(24, 10) NOT NULL CHECK (factor > 0),
    item_id     UUID,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uom_conversion_key ON uom_conversion (from_uom, to_uom,
    COALESCE(item_id, '00000000-0000-0000-0000-000000000000'::uuid));

-- Item families (unlimited tree, materialised path)
CREATE TABLE item_family (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    parent_id   UUID REFERENCES item_family (id),
    code        VARCHAR(40) NOT NULL,
    name_fr     VARCHAR(200) NOT NULL,
    name_ar     VARCHAR(200),
    path        VARCHAR(4000) NOT NULL,
    depth       INT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);
CREATE INDEX item_family_path_idx ON item_family (company_id, path varchar_pattern_ops);

-- Items
CREATE TABLE item (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(60) NOT NULL,
    name_fr     VARCHAR(300) NOT NULL,
    name_ar     VARCHAR(300),
    family_id   UUID REFERENCES item_family (id),
    item_type   VARCHAR(20) NOT NULL,
    stock_uom   VARCHAR(20) NOT NULL REFERENCES uom (code),
    sales_uom   VARCHAR(20) NOT NULL REFERENCES uom (code),
    weight_uom  VARCHAR(20) NOT NULL REFERENCES uom (code),
    catch_weight BOOLEAN NOT NULL DEFAULT FALSE,
    nominal_weight NUMERIC(18, 3),
    weight_tolerance_pct NUMERIC(9, 3),
    storage_condition VARCHAR(10) NOT NULL DEFAULT 'DRY',
    temp_min    NUMERIC(6, 2),
    temp_max    NUMERIC(6, 2),
    shelf_life_days INT,
    shelf_life_type VARCHAR(3),
    lot_managed BOOLEAN NOT NULL DEFAULT TRUE,
    picking_policy VARCHAR(4) NOT NULL DEFAULT 'FEFO',
    vat_code    VARCHAR(20),
    account_category VARCHAR(40),
    status      VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    submitted_by VARCHAR(100),
    validated_by VARCHAR(100),
    validated_at TIMESTAMPTZ,
    block_reason VARCHAR(600),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code),
    CHECK (item_type IN ('RAW_MATERIAL', 'CARCASS', 'CUT', 'FINISHED', 'BY_PRODUCT', 'PACKAGING', 'SPARE_PART',
                         'SERVICE', 'LIVESTOCK', 'CONSUMABLE')),
    CHECK (storage_condition IN ('FRESH', 'FROZEN', 'DRY', 'AMBIENT')),
    CHECK (status IN ('DRAFT', 'PENDING_VALIDATION', 'ACTIVE', 'BLOCKED')),
    CHECK (picking_policy IN ('FEFO', 'FIFO'))
);
CREATE INDEX item_name_trgm_idx ON item USING gin (name_fr gin_trgm_ops);
CREATE INDEX item_family_idx ON item (family_id);
CREATE INDEX item_status_idx ON item (company_id, status);

CREATE TABLE item_packaging (
    item_id     UUID NOT NULL REFERENCES item (id) ON DELETE CASCADE,
    level_no    INT NOT NULL,
    name        VARCHAR(60) NOT NULL,
    quantity_per_parent NUMERIC(18, 3) NOT NULL CHECK (quantity_per_parent > 0),
    uom         VARCHAR(20) NOT NULL REFERENCES uom (code),
    gtin        VARCHAR(14),
    PRIMARY KEY (item_id, level_no)
);

CREATE TABLE item_barcode (
    id          UUID PRIMARY KEY,
    item_id     UUID NOT NULL REFERENCES item (id) ON DELETE CASCADE,
    code        VARCHAR(48) NOT NULL UNIQUE,
    kind        VARCHAR(10) NOT NULL DEFAULT 'GTIN13'
);

-- Business partners (customers, suppliers, breeders, carriers, providers, employees)
CREATE TABLE partner (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(40) NOT NULL,
    legal_name  VARCHAR(300) NOT NULL,
    legal_form  VARCHAR(30) NOT NULL DEFAULT 'SARL',
    roles       VARCHAR(200) NOT NULL,
    rc          VARCHAR(40),
    nif         VARCHAR(40),
    nis         VARCHAR(40),
    ai          VARCHAR(40),
    currency    VARCHAR(3) NOT NULL DEFAULT 'DZD',
    payment_terms_days INT NOT NULL DEFAULT 30,
    credit_limit NUMERIC(20, 2),
    price_group VARCHAR(40),
    sales_rep   VARCHAR(100),
    status      VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    validated_by VARCHAR(100),
    validated_at TIMESTAMPTZ,
    block_reason VARCHAR(600),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code),
    CHECK (status IN ('DRAFT', 'ACTIVE', 'BLOCKED'))
);
CREATE INDEX partner_name_trgm_idx ON partner USING gin (legal_name gin_trgm_ops);
CREATE INDEX partner_nif_idx ON partner (company_id, nif);
CREATE INDEX partner_rc_idx ON partner (company_id, rc);

CREATE TABLE partner_address (
    id          UUID PRIMARY KEY,
    partner_id  UUID NOT NULL REFERENCES partner (id) ON DELETE CASCADE,
    kind        VARCHAR(10) NOT NULL DEFAULT 'BILLING',
    line1       VARCHAR(300) NOT NULL,
    wilaya      VARCHAR(80),
    commune     VARCHAR(80),
    postal_code VARCHAR(10),
    country     VARCHAR(2) NOT NULL DEFAULT 'DZ'
);

CREATE TABLE partner_contact (
    id          UUID PRIMARY KEY,
    partner_id  UUID NOT NULL REFERENCES partner (id) ON DELETE CASCADE,
    full_name   VARCHAR(200) NOT NULL,
    job_title   VARCHAR(100),
    phone       VARCHAR(40),
    email       VARCHAR(200)
);

CREATE TABLE partner_bank_account (
    id          UUID PRIMARY KEY,
    partner_id  UUID NOT NULL REFERENCES partner (id),
    bank_name   VARCHAR(120),
    rib         VARCHAR(40) NOT NULL,
    iban        VARCHAR(40),
    swift       VARCHAR(20),
    currency    VARCHAR(3) NOT NULL DEFAULT 'DZD',
    status      VARCHAR(20) NOT NULL DEFAULT 'PENDING_CALLBACK',
    entered_by  VARCHAR(100) NOT NULL,
    entered_at  TIMESTAMPTZ NOT NULL,
    callback_by VARCHAR(100),
    callback_at TIMESTAMPTZ,
    callback_note VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CHECK (status IN ('PENDING_CALLBACK', 'ACTIVE', 'REJECTED', 'INACTIVE'))
);
CREATE INDEX partner_bank_account_partner_idx ON partner_bank_account (partner_id);

-- Logistics organisation: warehouses > zones > locations
CREATE TABLE warehouse (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    site_id     UUID NOT NULL,
    code        VARCHAR(40) NOT NULL,
    name        VARCHAR(200) NOT NULL,
    kind        VARCHAR(20) NOT NULL DEFAULT 'CENTRAL',
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);

CREATE TABLE storage_zone (
    id          UUID PRIMARY KEY,
    warehouse_id UUID NOT NULL REFERENCES warehouse (id),
    code        VARCHAR(40) NOT NULL,
    name        VARCHAR(200) NOT NULL,
    kind        VARCHAR(20) NOT NULL DEFAULT 'STORAGE',
    temperature_class VARCHAR(10) NOT NULL DEFAULT 'DRY',
    temp_min    NUMERIC(6, 2),
    temp_max    NUMERIC(6, 2),
    cold_room_number INT,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (warehouse_id, code),
    CHECK (kind IN ('STORAGE', 'QUARANTINE', 'NC_ISOLATION', 'PICKING', 'DOCK', 'SHOP', 'PRODUCTION', 'TRANSIT')),
    CHECK (temperature_class IN ('FRESH', 'FROZEN', 'DRY', 'AMBIENT'))
);

CREATE TABLE location (
    id          UUID PRIMARY KEY,
    zone_id     UUID NOT NULL REFERENCES storage_zone (id),
    code        VARCHAR(60) NOT NULL,
    aisle       VARCHAR(10),
    bay         VARCHAR(10),
    level_code  VARCHAR(10),
    capacity_pallets INT,
    capacity_kg NUMERIC(18, 3),
    capacity_m3 NUMERIC(18, 3),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    blocked     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (zone_id, code)
);

-- Data governance (Annexe I): owner role and mandatory fields per object
CREATE TABLE data_owner (
    object_type VARCHAR(40) PRIMARY KEY,
    owner_role  VARCHAR(80) NOT NULL,
    mandatory_fields VARCHAR(1000) NOT NULL,
    governance_rule VARCHAR(1000)
);

INSERT INTO data_owner (object_type, owner_role, mandatory_fields, governance_rule) VALUES
 ('ITEM', 'KEY_USER_INVENTORY', 'familyId,stockUom,storageCondition,shelfLifeDays,vatCode,accountCategory',
  'Création par les utilisateurs habilités, validation par le propriétaire de la donnée avant toute utilisation'),
 ('PARTNER', 'KEY_USER_FINANCE', 'rc,nif,nis,address,contact',
  'Contrôle RC/NIF/NIS, détection des doublons, RIB sous contre-appel'),
 ('LOCATION', 'KEY_USER_WAREHOUSE', 'zoneId,capacityPallets',
  'Adressage allée/travée/niveau, capacités renseignées');

INSERT INTO uom (id, code, name_fr, name_ar, name_en, kind, decimals, created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), 'PCE', 'Pièce', 'قطعة', 'Piece', 'COUNT', 0, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'COL', 'Colis', 'طرد', 'Parcel', 'COUNT', 0, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'CRT', 'Carton', 'كرتون', 'Carton', 'COUNT', 0, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'PAL', 'Palette', 'منصة', 'Pallet', 'COUNT', 0, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'TET', 'Tête', 'رأس', 'Head', 'COUNT', 0, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'KG', 'Kilogramme', 'كيلوغرام', 'Kilogram', 'WEIGHT', 3, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'G', 'Gramme', 'غرام', 'Gram', 'WEIGHT', 0, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'T', 'Tonne', 'طن', 'Tonne', 'WEIGHT', 3, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'L', 'Litre', 'لتر', 'Litre', 'VOLUME', 3, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'M3', 'Mètre cube', 'متر مكعب', 'Cubic metre', 'VOLUME', 3, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'M', 'Mètre', 'متر', 'Metre', 'LENGTH', 3, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'H', 'Heure', 'ساعة', 'Hour', 'TIME', 2, now(), 'system', now(), 'system');

INSERT INTO uom_conversion (id, from_uom, to_uom, factor, created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), 'T', 'KG', 1000, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'KG', 'G', 1000, now(), 'system', now(), 'system'),
 (gen_random_uuid(), 'M3', 'L', 1000, now(), 'system', now(), 'system');
