-- Algerian taxes as dated, parameterisable tables. Rates must be reviewed at every finance law (LF).
CREATE TABLE tax_definition (
    code        VARCHAR(30) PRIMARY KEY,
    kind        VARCHAR(15) NOT NULL CHECK (kind IN ('VAT', 'STAMP', 'IBS', 'IRG', 'WITHHOLDING', 'PAYROLL', 'OTHER')),
    label_fr    VARCHAR(200) NOT NULL,
    label_ar    VARCHAR(200),
    account_number VARCHAR(20),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    note        VARCHAR(600),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Flat rate (rate) or progressive brackets [{"from":0,"to":30000,"rate":1}, ...] with optional min/max
CREATE TABLE tax_rate (
    id          UUID PRIMARY KEY,
    tax_code    VARCHAR(30) NOT NULL REFERENCES tax_definition (code),
    valid_from  DATE NOT NULL,
    rate        NUMERIC(9, 4),
    brackets    JSONB,
    minimum     NUMERIC(20, 2),
    maximum     NUMERIC(20, 2),
    marginal    BOOLEAN NOT NULL DEFAULT FALSE,
    legal_reference VARCHAR(200),
    created_by  VARCHAR(100) NOT NULL DEFAULT 'system',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tax_code, valid_from)
);

CREATE TABLE tax_declaration (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    form        VARCHAR(20) NOT NULL,
    period_from DATE NOT NULL,
    period_to   DATE NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'DRAFT',
    content     JSONB NOT NULL,
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    settlement_entry_id UUID,
    UNIQUE (company_id, form, period_from)
);

INSERT INTO tax_definition (code, kind, label_fr, label_ar, account_number, active, note) VALUES
 ('VAT19', 'VAT', 'TVA taux normal', 'الرسم على القيمة المضافة - المعدل العادي', '4457', TRUE, NULL),
 ('VAT9', 'VAT', 'TVA taux réduit', 'الرسم على القيمة المضافة - المعدل المخفض', '4457', TRUE, NULL),
 ('VAT0', 'VAT', 'Exonéré de TVA', 'معفى من الرسم', NULL, TRUE, NULL),
 ('STAMP_CASH', 'STAMP', 'Droit de timbre sur paiements en espèces', 'حق الطابع على الدفع نقدا', '447', TRUE,
  'Barème à vérifier à chaque loi de finances'),
 ('IBS_PROD', 'IBS', 'IBS — activités de production', 'الضريبة على أرباح الشركات - الإنتاج', '444', TRUE, NULL),
 ('IBS_STD', 'IBS', 'IBS — autres activités', 'الضريبة على أرباح الشركات - أنشطة أخرى', '444', TRUE, NULL),
 ('IRG_SALARY', 'IRG', 'IRG sur salaires (barème annuel)', 'الضريبة على الدخل الإجمالي - الأجور', '442', TRUE,
  'Barème annuel ; abattements et dispositifs particuliers paramétrés en paie'),
 ('WHT_NONRESIDENT', 'WITHHOLDING', 'Retenue à la source prestataires étrangers', 'اقتطاع من المصدر', '442', TRUE, NULL),
 ('TAP', 'OTHER', 'Taxe sur l''activité professionnelle', 'الرسم على النشاط المهني', NULL, FALSE,
  'Abrogée par la loi de finances 2024 : conservée inactive pour l''historique');

INSERT INTO tax_rate (id, tax_code, valid_from, rate, brackets, minimum, maximum, marginal, legal_reference) VALUES
 (gen_random_uuid(), 'VAT19', DATE '2017-01-01', 19, NULL, NULL, NULL, FALSE, 'LF 2017'),
 (gen_random_uuid(), 'VAT9', DATE '2017-01-01', 9, NULL, NULL, NULL, FALSE, 'LF 2017'),
 (gen_random_uuid(), 'VAT0', DATE '2000-01-01', 0, NULL, NULL, NULL, FALSE, NULL),
 (gen_random_uuid(), 'STAMP_CASH', DATE '2022-01-01', NULL,
  '[{"from":0,"to":300,"rate":0},{"from":300,"to":30000,"rate":1},{"from":30000,"to":100000,"rate":1.5},{"from":100000,"to":null,"rate":2}]',
  NULL, NULL, FALSE, 'Barème illustratif — à confirmer (LF en vigueur)'),
 (gen_random_uuid(), 'IBS_PROD', DATE '2015-01-01', 19, NULL, NULL, NULL, FALSE, NULL),
 (gen_random_uuid(), 'IBS_STD', DATE '2015-01-01', 26, NULL, NULL, NULL, FALSE, NULL),
 (gen_random_uuid(), 'IRG_SALARY', DATE '2022-01-01', NULL,
  '[{"from":0,"to":240000,"rate":0},{"from":240000,"to":480000,"rate":23},{"from":480000,"to":960000,"rate":27},{"from":960000,"to":1920000,"rate":30},{"from":1920000,"to":3840000,"rate":33},{"from":3840000,"to":null,"rate":35}]',
  NULL, NULL, TRUE, 'LF 2022 — barème annuel'),
 (gen_random_uuid(), 'WHT_NONRESIDENT', DATE '2015-01-01', 30, NULL, NULL, NULL, FALSE, NULL);
