-- Payroll: parameterised pay items and dated income-tax brackets, monthly variable elements, payroll runs and payslips.
CREATE TABLE pay_item (
    company_id       UUID NOT NULL,
    code             VARCHAR(20) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    kind             VARCHAR(10) NOT NULL CHECK (kind IN ('GAIN', 'DEDUCTION')),
    contributory     BOOLEAN NOT NULL,
    taxable          BOOLEAN NOT NULL,
    hourly           BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (company_id, code)
);

CREATE TABLE tax_bracket (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    valid_from       DATE NOT NULL,
    lower_bound      NUMERIC(20, 2) NOT NULL,
    upper_bound      NUMERIC(20, 2),
    rate             NUMERIC(6, 3) NOT NULL
);
CREATE INDEX tax_bracket_idx ON tax_bracket (company_id, valid_from DESC, lower_bound);

CREATE TABLE variable_element (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    employee_id      UUID NOT NULL,
    period           DATE NOT NULL,
    item_code        VARCHAR(20) NOT NULL,
    quantity         NUMERIC(10, 2),
    amount           NUMERIC(20, 2),
    comment          VARCHAR(500),
    recorded_by      VARCHAR(100) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX variable_element_idx ON variable_element (company_id, period, employee_id);

CREATE TABLE payroll_run (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    period           DATE NOT NULL,
    status           VARCHAR(10) NOT NULL DEFAULT 'COMPUTED'
        CHECK (status IN ('COMPUTED', 'VALIDATED', 'PAID')),
    headcount        INTEGER NOT NULL,
    gross_total      NUMERIC(20, 2) NOT NULL,
    cnas_employee    NUMERIC(20, 2) NOT NULL,
    cnas_employer    NUMERIC(20, 2) NOT NULL,
    irg_total        NUMERIC(20, 2) NOT NULL,
    net_total        NUMERIC(20, 2) NOT NULL,
    previous_gross   NUMERIC(20, 2),
    variation_pct    NUMERIC(8, 2),
    justification    VARCHAR(1000),
    computed_by      VARCHAR(100) NOT NULL,
    computed_at      TIMESTAMPTZ NOT NULL,
    validated_by     VARCHAR(100),
    validated_at     TIMESTAMPTZ,
    paid_by          VARCHAR(100),
    paid_at          TIMESTAMPTZ,
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number),
    UNIQUE (company_id, period)
);

CREATE TABLE payslip (
    id               UUID PRIMARY KEY,
    run_id           UUID NOT NULL REFERENCES payroll_run (id),
    employee_id      UUID NOT NULL,
    matricule        VARCHAR(40) NOT NULL,
    full_name        VARCHAR(250) NOT NULL,
    cost_center      VARCHAR(40),
    base_salary      NUMERIC(20, 2) NOT NULL,
    unpaid_days      NUMERIC(8, 2) NOT NULL,
    gross            NUMERIC(20, 2) NOT NULL,
    cnas_base        NUMERIC(20, 2) NOT NULL,
    cnas_employee    NUMERIC(20, 2) NOT NULL,
    taxable          NUMERIC(20, 2) NOT NULL,
    irg              NUMERIC(20, 2) NOT NULL,
    net              NUMERIC(20, 2) NOT NULL,
    cnas_employer    NUMERIC(20, 2) NOT NULL,
    cnas_number      VARCHAR(40),
    bank_rib         VARCHAR(40)
);
CREATE INDEX payslip_run_idx ON payslip (run_id, matricule);
CREATE INDEX payslip_employee_idx ON payslip (employee_id);

CREATE TABLE payslip_line (
    payslip_id       UUID NOT NULL REFERENCES payslip (id),
    seq              INTEGER NOT NULL,
    code             VARCHAR(20) NOT NULL,
    label            VARCHAR(200) NOT NULL,
    base             NUMERIC(20, 2),
    rate             NUMERIC(10, 4),
    amount           NUMERIC(20, 2) NOT NULL,
    PRIMARY KEY (payslip_id, seq)
);
