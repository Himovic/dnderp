-- Finance & accounting (Algerian SCF), multi-company, multi-chart.

-- Chart templates (legal standard charts; companies instantiate one or more charts from them)
CREATE TABLE chart_template_account (
    template    VARCHAR(20) NOT NULL,
    number      VARCHAR(20) NOT NULL,
    label_fr    VARCHAR(300) NOT NULL,
    label_ar    VARCHAR(300),
    PRIMARY KEY (template, number)
);

CREATE TABLE chart (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(20) NOT NULL,
    label       VARCHAR(200) NOT NULL,
    is_default  BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);

CREATE TABLE account (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    chart_id    UUID NOT NULL REFERENCES chart (id),
    number      VARCHAR(20) NOT NULL,
    label_fr    VARCHAR(300) NOT NULL,
    label_ar    VARCHAR(300),
    account_class INT NOT NULL CHECK (account_class BETWEEN 1 AND 9),
    auxiliary   VARCHAR(10) NOT NULL DEFAULT 'NONE' CHECK (auxiliary IN ('NONE', 'CUSTOMER', 'SUPPLIER', 'EMPLOYEE')),
    lettering   BOOLEAN NOT NULL DEFAULT FALSE,
    analytic_required BOOLEAN NOT NULL DEFAULT FALSE,
    postable    BOOLEAN NOT NULL DEFAULT TRUE,
    group_account VARCHAR(40),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (chart_id, number)
);
CREATE INDEX account_company_number_idx ON account (company_id, number);

-- Fiscal years and periods (closing per module)
CREATE TABLE fiscal_year (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(10) NOT NULL,
    start_date  DATE NOT NULL,
    end_date    DATE NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);

CREATE TABLE period (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    fiscal_year_id UUID NOT NULL REFERENCES fiscal_year (id),
    number      INT NOT NULL,
    start_date  DATE NOT NULL,
    end_date    DATE NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    closed_modules VARCHAR(1000) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (fiscal_year_id, number)
);
CREATE INDEX period_dates_idx ON period (company_id, start_date, end_date);

-- Journals
CREATE TABLE journal (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(20) NOT NULL,
    label       VARCHAR(200) NOT NULL,
    journal_type VARCHAR(12) NOT NULL CHECK (journal_type IN ('PURCHASE', 'SALE', 'BANK', 'CASH', 'GENERAL',
                                                              'OPENING', 'PAYROLL', 'STOCK', 'ASSET', 'CLOSING')),
    attachment_required BOOLEAN NOT NULL DEFAULT FALSE,
    attachment_threshold NUMERIC(20, 2),
    validation_required BOOLEAN NOT NULL DEFAULT TRUE,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);

-- Journal entries (immutable once validated; corrections by reversal)
CREATE TABLE entry (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    journal_id  UUID NOT NULL REFERENCES journal (id),
    period_id   UUID NOT NULL REFERENCES period (id),
    number      VARCHAR(40),
    entry_date  DATE NOT NULL,
    reference   VARCHAR(100),
    description VARCHAR(500) NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'VALIDATED')),
    source_module VARCHAR(40),
    source_type VARCHAR(60),
    source_id   VARCHAR(100),
    reversal_of UUID REFERENCES entry (id),
    reversed_by UUID REFERENCES entry (id),
    total_debit NUMERIC(20, 2) NOT NULL DEFAULT 0,
    total_credit NUMERIC(20, 2) NOT NULL DEFAULT 0,
    validated_by VARCHAR(100),
    validated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX entry_company_date_idx ON entry (company_id, entry_date);
CREATE INDEX entry_source_idx ON entry (source_type, source_id);
CREATE UNIQUE INDEX entry_number_idx ON entry (company_id, number) WHERE number IS NOT NULL;

CREATE TABLE entry_line (
    id          UUID PRIMARY KEY,
    entry_id    UUID NOT NULL REFERENCES entry (id) ON DELETE CASCADE,
    line_no     INT NOT NULL,
    account_id  UUID NOT NULL REFERENCES account (id),
    partner_id  UUID,
    description VARCHAR(500),
    debit       NUMERIC(20, 2) NOT NULL DEFAULT 0 CHECK (debit >= 0),
    credit      NUMERIC(20, 2) NOT NULL DEFAULT 0 CHECK (credit >= 0),
    currency    VARCHAR(3) NOT NULL DEFAULT 'DZD',
    currency_amount NUMERIC(20, 2),
    exchange_rate NUMERIC(20, 8),
    due_date    DATE,
    lettering_code VARCHAR(60),
    lettered_at TIMESTAMPTZ,
    CHECK (debit = 0 OR credit = 0)
);
CREATE INDEX entry_line_account_idx ON entry_line (account_id);
CREATE INDEX entry_line_partner_idx ON entry_line (partner_id) WHERE partner_id IS NOT NULL;
CREATE INDEX entry_line_open_idx ON entry_line (account_id, partner_id) WHERE lettering_code IS NULL;

-- Analytics: unlimited axes and values, allocation keys
CREATE TABLE analytic_axis (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(30) NOT NULL,
    label       VARCHAR(200) NOT NULL,
    required_for_classes VARCHAR(40) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, code)
);

CREATE TABLE analytic_value (
    id          UUID PRIMARY KEY,
    axis_id     UUID NOT NULL REFERENCES analytic_axis (id),
    code        VARCHAR(40) NOT NULL,
    label       VARCHAR(200) NOT NULL,
    parent_code VARCHAR(40),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (axis_id, code)
);

CREATE TABLE allocation_key (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(40) NOT NULL,
    axis_code   VARCHAR(30) NOT NULL,
    distribution JSONB NOT NULL,
    UNIQUE (company_id, code)
);

CREATE TABLE entry_line_analytic (
    id          UUID PRIMARY KEY,
    line_id     UUID NOT NULL REFERENCES entry_line (id) ON DELETE CASCADE,
    axis_code   VARCHAR(30) NOT NULL,
    value_code  VARCHAR(40) NOT NULL,
    amount      NUMERIC(20, 2) NOT NULL
);
CREATE INDEX entry_line_analytic_idx ON entry_line_analytic (axis_code, value_code);

-- Recurring entries
CREATE TABLE recurring_entry (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    journal_id  UUID NOT NULL REFERENCES journal (id),
    label       VARCHAR(300) NOT NULL,
    frequency   VARCHAR(10) NOT NULL CHECK (frequency IN ('MONTHLY', 'QUARTERLY', 'YEARLY')),
    next_date   DATE NOT NULL,
    end_date    DATE,
    lines       JSONB NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

-- Posting schemes: accounting rules per business event (company override or global default)
CREATE TABLE posting_scheme (
    id          UUID PRIMARY KEY,
    company_id  UUID,
    event_type  VARCHAR(60) NOT NULL,
    journal_code VARCHAR(20) NOT NULL,
    description VARCHAR(300) NOT NULL,
    rules       JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL, created_by VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL, updated_by VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX posting_scheme_key ON posting_scheme (event_type,
    COALESCE(company_id, '00000000-0000-0000-0000-000000000000'::uuid));

-- Exchange rates (dated, per type)
CREATE TABLE exchange_rate (
    id          UUID PRIMARY KEY,
    currency    VARCHAR(3) NOT NULL,
    rate_date   DATE NOT NULL,
    rate_type   VARCHAR(8) NOT NULL DEFAULT 'SPOT' CHECK (rate_type IN ('SPOT', 'AVERAGE', 'CLOSING')),
    rate_to_dzd NUMERIC(20, 8) NOT NULL CHECK (rate_to_dzd > 0),
    UNIQUE (currency, rate_date, rate_type)
);

-- Financial statements layout (SCF), parameterisable
CREATE TABLE report_line (
    id          UUID PRIMARY KEY,
    report      VARCHAR(20) NOT NULL,
    line_order  INT NOT NULL,
    code        VARCHAR(20) NOT NULL,
    label       VARCHAR(300) NOT NULL,
    account_prefixes VARCHAR(500) NOT NULL DEFAULT '',
    sign        INT NOT NULL DEFAULT 1,
    is_total    BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE (report, code)
);

-- Closing runs (monthly / annual) and their checks
CREATE TABLE closing_run (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    period_id   UUID NOT NULL REFERENCES period (id),
    closing_type VARCHAR(10) NOT NULL CHECK (closing_type IN ('MONTHLY', 'ANNUAL')),
    status      VARCHAR(10) NOT NULL,
    started_at  TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    duration_days NUMERIC(10, 2),
    started_by  VARCHAR(100) NOT NULL,
    checks      JSONB
);

-- SCF template (main accounts of classes 1 to 7)
INSERT INTO chart_template_account (template, number, label_fr, label_ar) VALUES
 ('SCF', '101', 'Capital émis', 'رأس المال الصادر'),
 ('SCF', '104', 'Primes liées au capital', 'علاوات مرتبطة برأس المال'),
 ('SCF', '106', 'Réserves', 'الاحتياطات'),
 ('SCF', '110', 'Report à nouveau créditeur', 'ترحيل من جديد دائن'),
 ('SCF', '119', 'Report à nouveau débiteur', 'ترحيل من جديد مدين'),
 ('SCF', '120', 'Résultat de l''exercice (bénéfice)', 'نتيجة السنة المالية (ربح)'),
 ('SCF', '129', 'Résultat de l''exercice (perte)', 'نتيجة السنة المالية (خسارة)'),
 ('SCF', '131', 'Subventions d''équipement', 'إعانات التجهيز'),
 ('SCF', '153', 'Provisions pour pensions et obligations similaires', 'مؤونات المعاشات'),
 ('SCF', '158', 'Autres provisions pour charges', 'مؤونات أخرى للأعباء'),
 ('SCF', '164', 'Emprunts auprès des établissements de crédit', 'اقتراضات لدى مؤسسات القرض'),
 ('SCF', '204', 'Logiciels informatiques et assimilés', 'برمجيات الإعلام الآلي'),
 ('SCF', '211', 'Terrains', 'الأراضي'),
 ('SCF', '213', 'Constructions', 'المباني'),
 ('SCF', '215', 'Installations techniques, matériel et outillage industriels', 'المنشآت التقنية والمعدات'),
 ('SCF', '2182', 'Matériel de transport', 'معدات النقل'),
 ('SCF', '2183', 'Matériel de bureau et informatique', 'معدات المكتب والإعلام الآلي'),
 ('SCF', '232', 'Immobilisations corporelles en cours', 'تثبيتات مادية قيد الإنجاز'),
 ('SCF', '238', 'Avances et acomptes versés sur immobilisations', 'تسبيقات على التثبيتات'),
 ('SCF', '275', 'Dépôts et cautionnements versés', 'ودائع وكفالات مدفوعة'),
 ('SCF', '2804', 'Amortissement des logiciels', 'اهتلاك البرمجيات'),
 ('SCF', '2813', 'Amortissement des constructions', 'اهتلاك المباني'),
 ('SCF', '2815', 'Amortissement des installations techniques', 'اهتلاك المنشآت التقنية'),
 ('SCF', '28182', 'Amortissement du matériel de transport', 'اهتلاك معدات النقل'),
 ('SCF', '28183', 'Amortissement du matériel de bureau et informatique', 'اهتلاك معدات المكتب'),
 ('SCF', '30', 'Stocks de marchandises', 'مخزونات البضائع'),
 ('SCF', '31', 'Matières premières et fournitures', 'المواد الأولية واللوازم'),
 ('SCF', '326', 'Emballages', 'التغليف'),
 ('SCF', '33', 'En-cours de production de biens', 'إنتاج سلع قيد التنفيذ'),
 ('SCF', '355', 'Produits finis', 'المنتجات التامة'),
 ('SCF', '358', 'Produits résiduels (déchets, rebuts, sous-produits)', 'المنتجات المتبقية'),
 ('SCF', '37', 'Stocks à l''extérieur (en cours de route)', 'مخزونات في الطريق'),
 ('SCF', '380', 'Achats stockés', 'مشتريات مخزنة'),
 ('SCF', '39', 'Pertes de valeur sur stocks', 'خسائر القيمة عن المخزونات'),
 ('SCF', '401', 'Fournisseurs de stocks et services', 'موردو المخزونات والخدمات'),
 ('SCF', '404', 'Fournisseurs d''immobilisations', 'موردو التثبيتات'),
 ('SCF', '408', 'Fournisseurs, factures non parvenues', 'موردون، فواتير لم تصل'),
 ('SCF', '409', 'Fournisseurs débiteurs : avances et acomptes', 'موردون مدينون'),
 ('SCF', '411', 'Clients', 'الزبائن'),
 ('SCF', '413', 'Clients, effets à recevoir', 'زبائن، أوراق قبض'),
 ('SCF', '416', 'Clients douteux', 'زبائن مشكوك فيهم'),
 ('SCF', '418', 'Clients, produits non encore facturés', 'زبائن، منتجات لم تفوتر'),
 ('SCF', '419', 'Clients créditeurs : avances reçues', 'زبائن دائنون'),
 ('SCF', '421', 'Personnel, rémunérations dues', 'المستخدمون، أجور مستحقة'),
 ('SCF', '425', 'Personnel, avances et acomptes accordés', 'المستخدمون، تسبيقات'),
 ('SCF', '431', 'Sécurité sociale (CNAS)', 'الضمان الاجتماعي'),
 ('SCF', '432', 'Autres organismes sociaux', 'هيئات اجتماعية أخرى'),
 ('SCF', '442', 'Impôts et taxes recouvrables sur des tiers (IRG retenu)', 'ضرائب ورسوم قابلة للاسترداد'),
 ('SCF', '444', 'État, impôt sur les résultats (IBS)', 'الدولة، الضريبة على الأرباح'),
 ('SCF', '4455', 'État, TVA à payer', 'الدولة، الرسم على القيمة المضافة المستحق'),
 ('SCF', '4456', 'TVA déductible', 'الرسم على القيمة المضافة القابل للخصم'),
 ('SCF', '4457', 'TVA collectée', 'الرسم على القيمة المضافة المحصل'),
 ('SCF', '447', 'Autres impôts, taxes et versements assimilés (droit de timbre)', 'ضرائب ورسوم أخرى'),
 ('SCF', '467', 'Autres comptes débiteurs ou créditeurs', 'حسابات مدينة أو دائنة أخرى'),
 ('SCF', '471', 'Comptes d''attente', 'حسابات الانتظار'),
 ('SCF', '486', 'Charges constatées d''avance', 'أعباء مسجلة مسبقا'),
 ('SCF', '487', 'Produits constatés d''avance', 'منتجات مسجلة مسبقا'),
 ('SCF', '491', 'Pertes de valeur sur comptes clients', 'خسائر القيمة عن حسابات الزبائن'),
 ('SCF', '512', 'Banques, comptes courants', 'البنوك، الحسابات الجارية'),
 ('SCF', '517', 'Autres organismes financiers', 'هيئات مالية أخرى'),
 ('SCF', '519', 'Concours bancaires courants', 'مساعدات بنكية جارية'),
 ('SCF', '531', 'Caisse', 'الصندوق'),
 ('SCF', '581', 'Virements internes de fonds', 'تحويلات داخلية للأموال'),
 ('SCF', '600', 'Achats de marchandises vendues', 'مشتريات البضائع المبيعة'),
 ('SCF', '601', 'Matières premières', 'المواد الأولية'),
 ('SCF', '602', 'Autres approvisionnements', 'تموينات أخرى'),
 ('SCF', '603', 'Variations des stocks', 'تغيرات المخزونات'),
 ('SCF', '604', 'Achats d''études et de prestations de services', 'مشتريات الدراسات والخدمات'),
 ('SCF', '607', 'Achats de matériels, équipements et travaux', 'مشتريات المعدات والتجهيزات'),
 ('SCF', '608', 'Frais accessoires d''achat', 'مصاريف ملحقة بالشراء'),
 ('SCF', '613', 'Locations', 'الإيجارات'),
 ('SCF', '615', 'Entretien, réparations et maintenance', 'الصيانة والتصليح'),
 ('SCF', '616', 'Primes d''assurances', 'أقساط التأمين'),
 ('SCF', '622', 'Rémunérations d''intermédiaires et honoraires', 'أتعاب'),
 ('SCF', '624', 'Transports de biens et transport collectif du personnel', 'نقل السلع'),
 ('SCF', '625', 'Déplacements, missions et réceptions', 'التنقلات والمهمات'),
 ('SCF', '626', 'Frais postaux et de télécommunications', 'مصاريف البريد والاتصالات'),
 ('SCF', '627', 'Services bancaires et assimilés', 'الخدمات البنكية'),
 ('SCF', '631', 'Rémunérations du personnel', 'أجور المستخدمين'),
 ('SCF', '635', 'Cotisations aux organismes sociaux', 'الاشتراكات في الهيئات الاجتماعية'),
 ('SCF', '642', 'Impôts et taxes non récupérables sur chiffre d''affaires', 'ضرائب ورسوم غير قابلة للاسترداد'),
 ('SCF', '645', 'Autres impôts et taxes (droit de timbre)', 'ضرائب ورسوم أخرى'),
 ('SCF', '652', 'Moins-values sur sorties d''actifs immobilisés', 'نواقص القيمة عن خروج الأصول'),
 ('SCF', '656', 'Amendes et pénalités', 'الغرامات والعقوبات'),
 ('SCF', '658', 'Autres charges de gestion courante', 'أعباء التسيير الجاري الأخرى'),
 ('SCF', '661', 'Charges d''intérêts', 'أعباء الفوائد'),
 ('SCF', '666', 'Pertes de change', 'خسائر الصرف'),
 ('SCF', '681', 'Dotations aux amortissements, provisions et pertes de valeur', 'مخصصات الاهتلاكات والمؤونات'),
 ('SCF', '695', 'Impôts sur les bénéfices (IBS)', 'الضرائب على الأرباح'),
 ('SCF', '700', 'Ventes de marchandises', 'مبيعات البضائع'),
 ('SCF', '701', 'Ventes de produits finis', 'مبيعات المنتجات التامة'),
 ('SCF', '703', 'Ventes de produits résiduels', 'مبيعات المنتجات المتبقية'),
 ('SCF', '706', 'Prestations de services', 'تأدية الخدمات'),
 ('SCF', '708', 'Produits des activités annexes', 'منتجات الأنشطة الملحقة'),
 ('SCF', '709', 'Rabais, remises et ristournes accordés', 'التخفيضات الممنوحة'),
 ('SCF', '72', 'Production stockée ou déstockée', 'الإنتاج المخزن'),
 ('SCF', '73', 'Production immobilisée', 'الإنتاج المثبت'),
 ('SCF', '74', 'Subventions d''exploitation', 'إعانات الاستغلال'),
 ('SCF', '752', 'Plus-values sur sorties d''actifs immobilisés', 'فوائض القيمة عن خروج الأصول'),
 ('SCF', '758', 'Autres produits de gestion courante', 'منتجات التسيير الجاري الأخرى'),
 ('SCF', '766', 'Gains de change', 'أرباح الصرف'),
 ('SCF', '781', 'Reprises d''exploitation sur pertes de valeur et provisions', 'استرجاعات الاستغلال');

-- SCF statements (simplified layout; lines are parameterisable)
INSERT INTO report_line (id, report, line_order, code, label, account_prefixes, sign, is_total) VALUES
 (gen_random_uuid(), 'BALANCE_ASSETS', 10, 'A1', 'Immobilisations incorporelles', '20,280,290', 1, FALSE),
 (gen_random_uuid(), 'BALANCE_ASSETS', 20, 'A2', 'Immobilisations corporelles', '21,22,23,281,282,291', 1, FALSE),
 (gen_random_uuid(), 'BALANCE_ASSETS', 30, 'A3', 'Immobilisations financières', '26,27,286,296', 1, FALSE),
 (gen_random_uuid(), 'BALANCE_ASSETS', 40, 'A4', 'Stocks et en-cours', '3', 1, FALSE),
 (gen_random_uuid(), 'BALANCE_ASSETS', 50, 'A5', 'Clients', '411,413,416,418,491', 1, FALSE),
 (gen_random_uuid(), 'BALANCE_ASSETS', 60, 'A6', 'Autres débiteurs et impôts', '409,425,4456,467,486', 1, FALSE),
 (gen_random_uuid(), 'BALANCE_ASSETS', 70, 'A7', 'Trésorerie', '512,517,531,581', 1, FALSE),
 (gen_random_uuid(), 'BALANCE_ASSETS', 99, 'AT', 'TOTAL ACTIF', '', 1, TRUE),
 (gen_random_uuid(), 'BALANCE_LIABILITIES', 10, 'P1', 'Capital et réserves', '101,104,106,110,119', -1, FALSE),
 (gen_random_uuid(), 'BALANCE_LIABILITIES', 20, 'P2', 'Résultat de l''exercice', '12,6,7', -1, FALSE),
 (gen_random_uuid(), 'BALANCE_LIABILITIES', 30, 'P3', 'Provisions et produits différés', '13,15', -1, FALSE),
 (gen_random_uuid(), 'BALANCE_LIABILITIES', 40, 'P4', 'Emprunts et dettes financières', '16,17', -1, FALSE),
 (gen_random_uuid(), 'BALANCE_LIABILITIES', 50, 'P5', 'Fournisseurs', '401,404,408,419', -1, FALSE),
 (gen_random_uuid(), 'BALANCE_LIABILITIES', 60, 'P6', 'Impôts et dettes sociales', '421,431,432,442,444,4455,4457,447', -1, FALSE),
 (gen_random_uuid(), 'BALANCE_LIABILITIES', 70, 'P7', 'Autres dettes et trésorerie passive', '471,487,519', -1, FALSE),
 (gen_random_uuid(), 'BALANCE_LIABILITIES', 99, 'PT', 'TOTAL PASSIF', '', -1, TRUE),
 (gen_random_uuid(), 'INCOME', 10, 'R1', 'Chiffre d''affaires', '70', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 20, 'R2', 'Variation des stocks et production immobilisée', '72,73', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 30, 'R3', 'Subventions d''exploitation', '74', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 40, 'R4', 'Achats consommés', '60', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 50, 'R5', 'Services extérieurs et autres consommations', '61,62', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 60, 'R6', 'Charges de personnel', '63', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 70, 'R7', 'Impôts, taxes et versements assimilés', '64', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 80, 'R8', 'Autres produits et charges opérationnels', '65,75', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 90, 'R9', 'Dotations et reprises', '68,78', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 100, 'R10', 'Résultat financier', '66,76', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 110, 'R11', 'Impôts sur les résultats', '69', -1, FALSE),
 (gen_random_uuid(), 'INCOME', 999, 'RN', 'RÉSULTAT NET DE L''EXERCICE', '', -1, TRUE);

-- Default posting schemes (global; companies may override). Accounts are SCF numbers.
-- Rule: {account | accountVar, side: DEBIT|CREDIT, amount: key, partner: bool, analytic: bool, label}
INSERT INTO posting_scheme (id, company_id, event_type, journal_code, description, rules,
                            created_at, created_by, updated_at, updated_by) VALUES
 (gen_random_uuid(), NULL, 'SUPPLIER_INVOICE', 'ACH', 'Facture fournisseur (charge HT, TVA déductible, fournisseur TTC)',
  '[{"accountVar":"expenseAccount","side":"DEBIT","amount":"net","analytic":true},
    {"account":"4456","side":"DEBIT","amount":"vat"},
    {"account":"401","side":"CREDIT","amount":"gross","partner":true,"dueDate":true}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'SUPPLIER_CREDIT_NOTE', 'ACH', 'Avoir fournisseur',
  '[{"account":"401","side":"DEBIT","amount":"gross","partner":true},
    {"accountVar":"expenseAccount","side":"CREDIT","amount":"net","analytic":true},
    {"account":"4456","side":"CREDIT","amount":"vat"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'CUSTOMER_INVOICE', 'VTE', 'Facture client (client TTC, ventes HT, TVA collectée, timbre)',
  '[{"account":"411","side":"DEBIT","amount":"gross","partner":true,"dueDate":true},
    {"accountVar":"revenueAccount","side":"CREDIT","amount":"net","analytic":true},
    {"account":"4457","side":"CREDIT","amount":"vat"},
    {"account":"447","side":"CREDIT","amount":"stamp"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'CUSTOMER_CREDIT_NOTE', 'VTE', 'Avoir client',
  '[{"accountVar":"revenueAccount","side":"DEBIT","amount":"net","analytic":true},
    {"account":"4457","side":"DEBIT","amount":"vat"},
    {"account":"411","side":"CREDIT","amount":"gross","partner":true}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'SUPPLIER_PAYMENT', 'BQ', 'Règlement fournisseur',
  '[{"account":"401","side":"DEBIT","amount":"amount","partner":true,"letterWith":"invoice"},
    {"accountVar":"bankAccount","side":"CREDIT","amount":"amount"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'CUSTOMER_RECEIPT', 'BQ', 'Encaissement client',
  '[{"accountVar":"bankAccount","side":"DEBIT","amount":"amount"},
    {"account":"411","side":"CREDIT","amount":"amount","partner":true,"letterWith":"invoice"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'BANK_FEES', 'BQ', 'Frais bancaires',
  '[{"account":"627","side":"DEBIT","amount":"amount","analytic":true},
    {"accountVar":"bankAccount","side":"CREDIT","amount":"amount"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'GOODS_RECEIPT', 'STK', 'Réception de stock (stock / factures non parvenues)',
  '[{"accountVar":"stockAccount","side":"DEBIT","amount":"value"},
    {"account":"408","side":"CREDIT","amount":"value","partner":true}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'STOCK_CONSUMPTION', 'STK', 'Consommation de stock',
  '[{"accountVar":"expenseAccount","side":"DEBIT","amount":"value","analytic":true},
    {"accountVar":"stockAccount","side":"CREDIT","amount":"value"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'INVENTORY_ADJUSTMENT', 'STK', 'Écart d''inventaire',
  '[{"account":"603","side":"DEBIT","amount":"loss","analytic":true},
    {"accountVar":"stockAccount","side":"CREDIT","amount":"loss"},
    {"accountVar":"stockAccount","side":"DEBIT","amount":"gain"},
    {"account":"603","side":"CREDIT","amount":"gain","analytic":true}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'DEPRECIATION', 'IMMO', 'Dotation aux amortissements',
  '[{"account":"681","side":"DEBIT","amount":"amount","analytic":true},
    {"accountVar":"depreciationAccount","side":"CREDIT","amount":"amount"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'ASSET_ACQUISITION', 'IMMO', 'Acquisition d''immobilisation',
  '[{"accountVar":"assetAccount","side":"DEBIT","amount":"net"},
    {"account":"4456","side":"DEBIT","amount":"vat"},
    {"account":"404","side":"CREDIT","amount":"gross","partner":true,"dueDate":true}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'PAYROLL', 'PAIE', 'Paie (brut, retenues, net à payer)',
  '[{"account":"631","side":"DEBIT","amount":"gross","analytic":true},
    {"account":"635","side":"DEBIT","amount":"employerContributions","analytic":true},
    {"account":"431","side":"CREDIT","amount":"socialContributions"},
    {"account":"442","side":"CREDIT","amount":"irg"},
    {"account":"421","side":"CREDIT","amount":"net"}]', now(), 'system', now(), 'system'),
 (gen_random_uuid(), NULL, 'VAT_SETTLEMENT', 'OD', 'Liquidation de la TVA (G50)',
  '[{"account":"4457","side":"DEBIT","amount":"collected"},
    {"account":"4456","side":"CREDIT","amount":"deductible"},
    {"account":"4455","side":"CREDIT","amount":"payable"}]', now(), 'system', now(), 'system');
