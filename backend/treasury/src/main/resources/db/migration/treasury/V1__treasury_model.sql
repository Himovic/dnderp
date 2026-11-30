-- Treasury & banks
CREATE TABLE bank_account (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(30) NOT NULL,
    bank_name   VARCHAR(120) NOT NULL,
    rib         VARCHAR(40) NOT NULL,
    iban        VARCHAR(40),
    currency    VARCHAR(3) NOT NULL DEFAULT 'DZD',
    gl_account  VARCHAR(20) NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    UNIQUE (company_id, code)
);

-- Signature mandates: a signatory may sign orders up to max_amount on an account
CREATE TABLE signatory_mandate (
    id          UUID PRIMARY KEY,
    bank_account_id UUID NOT NULL REFERENCES bank_account (id),
    username    VARCHAR(100) NOT NULL,
    max_amount  NUMERIC(20, 2) NOT NULL,
    valid_from  DATE NOT NULL,
    valid_to    DATE,
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL
);

-- Statement import formats (CSV/Excel layouts of Algerian banks), parameterisable
CREATE TABLE statement_format (
    code        VARCHAR(30) PRIMARY KEY,
    label       VARCHAR(200) NOT NULL,
    delimiter   VARCHAR(2) NOT NULL DEFAULT ';',
    skip_lines  INT NOT NULL DEFAULT 1,
    date_column INT NOT NULL,
    date_pattern VARCHAR(20) NOT NULL DEFAULT 'dd/MM/yyyy',
    label_column INT NOT NULL,
    reference_column INT,
    amount_column INT,
    debit_column INT,
    credit_column INT,
    decimal_comma BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE bank_statement (
    id          UUID PRIMARY KEY,
    bank_account_id UUID NOT NULL REFERENCES bank_account (id),
    statement_date DATE NOT NULL,
    opening_balance NUMERIC(20, 2),
    closing_balance NUMERIC(20, 2),
    filename    VARCHAR(300) NOT NULL,
    sha256      VARCHAR(64) NOT NULL,
    imported_by VARCHAR(100) NOT NULL,
    imported_at TIMESTAMPTZ NOT NULL,
    UNIQUE (bank_account_id, sha256)
);

CREATE TABLE statement_line (
    id          UUID PRIMARY KEY,
    statement_id UUID NOT NULL REFERENCES bank_statement (id),
    bank_account_id UUID NOT NULL REFERENCES bank_account (id),
    operation_date DATE NOT NULL,
    label       VARCHAR(500) NOT NULL,
    reference   VARCHAR(100),
    amount      NUMERIC(20, 2) NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'UNMATCHED' CHECK (status IN ('UNMATCHED', 'MATCHED', 'IGNORED')),
    ledger_line_id UUID,
    matched_by  VARCHAR(100),
    matched_at  TIMESTAMPTZ,
    match_rule  VARCHAR(40)
);
CREATE INDEX statement_line_status_idx ON statement_line (bank_account_id, status);
CREATE UNIQUE INDEX statement_line_ledger_idx ON statement_line (ledger_line_id) WHERE ledger_line_id IS NOT NULL;

-- Payment orders (double signature) built from proposals of due supplier items
CREATE TABLE payment_order (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    number      VARCHAR(40) NOT NULL,
    bank_account_id UUID NOT NULL REFERENCES bank_account (id),
    execution_date DATE NOT NULL,
    status      VARCHAR(12) NOT NULL CHECK (status IN ('DRAFT', 'SIGNED_1', 'APPROVED', 'EXECUTED', 'CANCELLED')),
    total       NUMERIC(20, 2) NOT NULL,
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    signer1     VARCHAR(100),
    signed1_at  TIMESTAMPTZ,
    signer2     VARCHAR(100),
    signed2_at  TIMESTAMPTZ,
    executed_by VARCHAR(100),
    executed_at TIMESTAMPTZ,
    transfer_file_sha256 VARCHAR(64),
    version     BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);

CREATE TABLE payment_order_line (
    id          UUID PRIMARY KEY,
    order_id    UUID NOT NULL REFERENCES payment_order (id),
    partner_id  UUID NOT NULL,
    partner_name VARCHAR(300) NOT NULL,
    rib         VARCHAR(40) NOT NULL,
    rib_entered_by VARCHAR(100) NOT NULL,
    amount      NUMERIC(20, 2) NOT NULL CHECK (amount > 0),
    reference   VARCHAR(100),
    open_item_line_id UUID,
    rib_warning VARCHAR(300)
);

-- Cash boxes (including shop tills) and movements
CREATE TABLE cash_box (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    code        VARCHAR(30) NOT NULL,
    label       VARCHAR(200) NOT NULL,
    gl_account  VARCHAR(20) NOT NULL DEFAULT '531',
    site_id     UUID,
    UNIQUE (company_id, code)
);

-- Cheques and bills (received / issued)
CREATE TABLE negotiable_instrument (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    kind        VARCHAR(10) NOT NULL CHECK (kind IN ('CHEQUE', 'BILL')),
    direction   VARCHAR(8) NOT NULL CHECK (direction IN ('RECEIVED', 'ISSUED')),
    number      VARCHAR(40) NOT NULL,
    bank        VARCHAR(120),
    partner_id  UUID,
    amount      NUMERIC(20, 2) NOT NULL,
    due_date    DATE NOT NULL,
    status      VARCHAR(12) NOT NULL DEFAULT 'PORTFOLIO'
        CHECK (status IN ('PORTFOLIO', 'REMITTED', 'CLEARED', 'BOUNCED', 'CANCELLED')),
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL
);

-- Manual forecast lines (taxes, payroll, investments…) completing ledger due dates
CREATE TABLE forecast_line (
    id          UUID PRIMARY KEY,
    company_id  UUID NOT NULL,
    forecast_date DATE NOT NULL,
    amount      NUMERIC(20, 2) NOT NULL,
    category    VARCHAR(40) NOT NULL,
    label       VARCHAR(300) NOT NULL,
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL
);

INSERT INTO statement_format (code, label, delimiter, skip_lines, date_column, date_pattern, label_column,
                              reference_column, amount_column, debit_column, credit_column, decimal_comma) VALUES
 ('GENERIC_SIGNED', 'CSV générique : date;libellé;référence;montant signé', ';', 1, 0, 'dd/MM/yyyy', 1, 2, 3, NULL, NULL, TRUE),
 ('GENERIC_DEBIT_CREDIT', 'CSV générique : date;libellé;référence;débit;crédit', ';', 1, 0, 'dd/MM/yyyy', 1, 2, NULL, 3, 4, TRUE);
