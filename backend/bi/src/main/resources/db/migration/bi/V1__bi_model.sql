-- Business intelligence: KPI parameters per company (from the modules' KpiProvider definitions), validated
-- parameter changes, dashboards, monthly snapshots (history), alerts, controlled exports, star views for BI tools.
CREATE TABLE kpi (
    company_id       UUID NOT NULL,
    code             VARCHAR(60) NOT NULL,
    domain           VARCHAR(30) NOT NULL,
    unit             VARCHAR(10) NOT NULL,
    higher_is_better BOOLEAN NOT NULL,
    warn_threshold   NUMERIC(20, 4),
    alert_threshold  NUMERIC(20, 4),
    target           NUMERIC(20, 4),
    confidential     BOOLEAN NOT NULL DEFAULT FALSE,
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    owner_role       VARCHAR(60),
    label_fr         VARCHAR(200) NOT NULL,
    label_en         VARCHAR(200),
    label_ar         VARCHAR(200),
    dimensions       VARCHAR(500) NOT NULL DEFAULT '',
    updated_by       VARCHAR(100) NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (company_id, code)
);
CREATE INDEX kpi_domain_idx ON kpi (company_id, domain);

CREATE TABLE kpi_change (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    kpi_code         VARCHAR(60) NOT NULL,
    before_value     TEXT NOT NULL,
    after_value      TEXT NOT NULL,
    reason           VARCHAR(1000) NOT NULL,
    status           VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requested_by     VARCHAR(100) NOT NULL,
    requested_at     TIMESTAMPTZ NOT NULL,
    decided_by       VARCHAR(100),
    decided_at       TIMESTAMPTZ,
    decision_comment VARCHAR(1000)
);
CREATE INDEX kpi_change_idx ON kpi_change (company_id, status, requested_at DESC);

CREATE TABLE dashboard (
    id               UUID PRIMARY KEY,
    code             VARCHAR(40) NOT NULL UNIQUE,
    label_fr         VARCHAR(200) NOT NULL,
    label_en         VARCHAR(200),
    label_ar         VARCHAR(200),
    icon             VARCHAR(40) NOT NULL DEFAULT 'insights',
    permission       VARCHAR(100) NOT NULL,
    position         INTEGER NOT NULL DEFAULT 0,
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL
);

CREATE TABLE dashboard_kpi (
    dashboard_id     UUID NOT NULL REFERENCES dashboard (id),
    kpi_code         VARCHAR(60) NOT NULL,
    seq              INTEGER NOT NULL,
    default_dimension VARCHAR(30),
    PRIMARY KEY (dashboard_id, kpi_code)
);

CREATE TABLE snapshot (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    kpi_code         VARCHAR(60) NOT NULL,
    period           DATE NOT NULL,
    period_end       DATE NOT NULL,
    value            NUMERIC(24, 4),
    level            VARCHAR(5) NOT NULL CHECK (level IN ('OK', 'WARN', 'ALERT', 'NONE')),
    warn_threshold   NUMERIC(20, 4),
    alert_threshold  NUMERIC(20, 4),
    duration_ms      INTEGER NOT NULL,
    computed_by      VARCHAR(100) NOT NULL,
    computed_at      TIMESTAMPTZ NOT NULL,
    frozen           BOOLEAN NOT NULL DEFAULT FALSE,
    frozen_by        VARCHAR(100),
    frozen_at        TIMESTAMPTZ,
    hash             VARCHAR(64) NOT NULL,
    UNIQUE (company_id, kpi_code, period)
);
CREATE INDEX snapshot_period_idx ON snapshot (company_id, period DESC, kpi_code);

CREATE TABLE alert (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    kpi_code         VARCHAR(60) NOT NULL,
    period           DATE NOT NULL,
    level            VARCHAR(5) NOT NULL CHECK (level IN ('WARN', 'ALERT')),
    value            NUMERIC(24, 4),
    threshold        NUMERIC(20, 4),
    status           VARCHAR(12) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'CLOSED')),
    raised_at        TIMESTAMPTZ NOT NULL,
    acknowledged_by  VARCHAR(100),
    acknowledged_at  TIMESTAMPTZ,
    comment          VARCHAR(1000),
    closed_at        TIMESTAMPTZ
);
CREATE INDEX alert_idx ON alert (company_id, status, raised_at DESC);
CREATE INDEX alert_kpi_idx ON alert (company_id, kpi_code, status);

CREATE TABLE export_log (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    kpi_code         VARCHAR(60) NOT NULL,
    content          VARCHAR(10) NOT NULL CHECK (content IN ('BREAKDOWN', 'DETAILS', 'HISTORY')),
    filters          TEXT NOT NULL,
    purpose          VARCHAR(500),
    confidential     BOOLEAN NOT NULL,
    row_count        INTEGER NOT NULL,
    sha256           VARCHAR(64) NOT NULL,
    exported_by      VARCHAR(100) NOT NULL,
    exported_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX export_log_idx ON export_log (company_id, exported_at DESC);

-- Star model for BI tools (Power BI…): facts = monthly snapshots, dimensions = KPI and period.
CREATE VIEW dim_kpi AS
SELECT company_id, code AS kpi_code, domain, unit, higher_is_better, warn_threshold, alert_threshold, target,
       confidential, label_fr, label_en, label_ar FROM kpi;
CREATE VIEW dim_period AS
SELECT DISTINCT period, period_end, EXTRACT(YEAR FROM period)::INTEGER AS year,
       EXTRACT(MONTH FROM period)::INTEGER AS month, EXTRACT(QUARTER FROM period)::INTEGER AS quarter FROM snapshot;
CREATE VIEW fact_kpi_snapshot AS
SELECT s.company_id, s.kpi_code, s.period, s.value, s.level, s.frozen, s.computed_at, s.hash FROM snapshot s;

-- Default dashboards (Annexe H); editable in the BI administration.
INSERT INTO dashboard (id, code, label_fr, label_en, label_ar, icon, permission, position, created_by, created_at)
VALUES
 (gen_random_uuid(), 'DG', 'Direction générale', 'General management', 'الإدارة العامة', 'insights', 'bi:dg:read', 1, 'system', now()),
 (gen_random_uuid(), 'FINANCE', 'Finance', 'Finance', 'المالية', 'account_balance', 'bi:finance:read', 2, 'system', now()),
 (gen_random_uuid(), 'SALES', 'Commercial', 'Sales', 'التجارة', 'storefront', 'bi:sales:read', 3, 'system', now()),
 (gen_random_uuid(), 'PURCHASING', 'Achats', 'Purchasing', 'المشتريات', 'shopping_cart', 'bi:purchasing:read', 4, 'system', now()),
 (gen_random_uuid(), 'WMS', 'Stocks et entrepôt', 'Stock and warehouse', 'المخزون والمستودع', 'warehouse', 'bi:wms:read', 5, 'system', now()),
 (gen_random_uuid(), 'PRODUCTION', 'Production', 'Production', 'الإنتاج', 'precision_manufacturing', 'bi:production:read', 6, 'system', now()),
 (gen_random_uuid(), 'QUALITY', 'Qualité', 'Quality', 'الجودة', 'verified', 'bi:quality:read', 7, 'system', now()),
 (gen_random_uuid(), 'MAINTENANCE', 'Maintenance', 'Maintenance', 'الصيانة', 'build', 'bi:maintenance:read', 8, 'system', now()),
 (gen_random_uuid(), 'HR', 'Ressources humaines', 'Human resources', 'الموارد البشرية', 'badge', 'bi:hr:read', 9, 'system', now()),
 (gen_random_uuid(), 'DSI', 'DSI', 'IT', 'مديرية الأنظمة', 'dns', 'bi:dsi:read', 10, 'system', now());

INSERT INTO dashboard_kpi (dashboard_id, kpi_code, seq, default_dimension)
SELECT d.id, v.kpi, v.seq, v.dim FROM dashboard d JOIN (VALUES
  ('DG', 'SAL_REVENUE', 1, 'CHANNEL'), ('DG', 'SAL_MARGIN_PCT', 2, NULL), ('DG', 'INV_STOCK_VALUE', 3, 'ITEM'),
  ('DG', 'SAL_SERVICE_RATE', 4, NULL), ('DG', 'FIN_CASH', 5, NULL), ('DG', 'PRD_YIELD', 6, 'ITEM'),
  ('DG', 'QUA_NC_COUNT', 7, 'SEVERITY'), ('DG', 'MNT_PREVENTIVE_ON_TIME', 8, NULL), ('DG', 'HR_HEADCOUNT', 9, 'UNIT'),
  ('FINANCE', 'FIN_CASH', 1, NULL), ('FINANCE', 'SAL_DSO', 2, NULL), ('FINANCE', 'SAL_OVERDUE', 3, 'AGING'),
  ('FINANCE', 'FIN_CLOSING_DAYS', 4, NULL), ('FINANCE', 'SAL_MARGIN', 5, 'CUSTOMER'),
  ('SALES', 'SAL_REVENUE', 1, 'CUSTOMER'), ('SALES', 'SAL_MARGIN', 2, 'CUSTOMER'), ('SALES', 'SAL_MARGIN_PCT', 3, NULL),
  ('SALES', 'SAL_SERVICE_RATE', 4, NULL), ('SALES', 'SAL_LEAD_TIME', 5, NULL), ('SALES', 'SAL_OVERDUE', 6, 'AGING'),
  ('PURCHASING', 'PUR_LEAD_TIME', 1, NULL), ('PURCHASING', 'PUR_SUPPLIER_ON_TIME', 2, 'SUPPLIER'),
  ('PURCHASING', 'PUR_SPEND', 3, 'SUPPLIER'),
  ('WMS', 'INV_STOCK_VALUE', 1, 'ITEM'), ('WMS', 'INV_COVERAGE_DAYS', 2, NULL), ('WMS', 'INV_NEAR_EXPIRY', 3, 'ITEM'),
  ('WMS', 'INV_COUNT_ACCURACY', 4, NULL), ('WMS', 'INV_COUNT_VARIANCE', 5, 'SESSION'), ('WMS', 'WMS_LINES_PER_HOUR', 6, 'PICKER'),
  ('WMS', 'WMS_ON_TIME_PICK', 7, NULL),
  ('PRODUCTION', 'PRD_VOLUME', 1, 'ITEM'), ('PRODUCTION', 'PRD_YIELD', 2, 'ITEM'), ('PRODUCTION', 'PRD_YIELD_GAP', 3, 'ORDER'),
  ('PRODUCTION', 'PRD_SCRAP_RATE', 4, 'ITEM'), ('PRODUCTION', 'PRD_SCRAP_VALUE', 5, 'ITEM'), ('PRODUCTION', 'PRD_DOWNTIME', 6, 'REASON'),
  ('QUALITY', 'QUA_NC_COUNT', 1, 'SEVERITY'), ('QUALITY', 'QUA_NC_COST', 2, 'SOURCE'), ('QUALITY', 'QUA_RELEASE_DAYS', 3, NULL),
  ('MAINTENANCE', 'MNT_PREVENTIVE_ON_TIME', 1, NULL), ('MAINTENANCE', 'MNT_MTTR', 2, 'EQUIPMENT'),
  ('MAINTENANCE', 'MNT_MTBF', 3, 'EQUIPMENT'), ('MAINTENANCE', 'MNT_AVAILABILITY', 4, 'EQUIPMENT'),
  ('MAINTENANCE', 'MNT_COST', 5, 'EQUIPMENT'),
  ('HR', 'HR_HEADCOUNT', 1, 'UNIT'), ('HR', 'HR_ABSENTEEISM', 2, 'UNIT'), ('HR', 'HR_TURNOVER', 3, NULL),
  ('HR', 'HR_TRAINING_RATE', 4, NULL), ('HR', 'HR_SKILL_GAPS', 5, 'POSITION'), ('HR', 'PAY_MASS', 6, 'COST_CENTER'),
  ('DSI', 'DSI_OPEN_INCIDENTS', 1, 'PRIORITY'), ('DSI', 'DSI_RESOLUTION_HOURS', 2, 'PRIORITY'))
  AS v(dash, kpi, seq, dim) ON v.dash = d.code;
