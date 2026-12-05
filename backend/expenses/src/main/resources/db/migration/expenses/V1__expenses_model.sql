-- Expense reports of employees: lines by category with receipts, approval, accounting control, reimbursement.
CREATE TABLE expense_report (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    number           VARCHAR(40) NOT NULL,
    employee_id      UUID NOT NULL,
    title            VARCHAR(300) NOT NULL,
    status           VARCHAR(10) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'CHECKED', 'PAID', 'REJECTED')),
    total            NUMERIC(20, 2) NOT NULL DEFAULT 0,
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    submitted_at     TIMESTAMPTZ,
    approved_by      VARCHAR(100),
    approved_at      TIMESTAMPTZ,
    checked_by       VARCHAR(100),
    checked_at       TIMESTAMPTZ,
    paid_by          VARCHAR(100),
    paid_at          TIMESTAMPTZ,
    decision_comment VARCHAR(1000),
    version          BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX expense_report_idx ON expense_report (company_id, status, created_at DESC);
CREATE INDEX expense_report_employee_idx ON expense_report (employee_id);

CREATE TABLE expense_line (
    id               UUID PRIMARY KEY,
    report_id        UUID NOT NULL REFERENCES expense_report (id),
    expense_date     DATE NOT NULL,
    category         VARCHAR(10) NOT NULL CHECK (category IN ('MEAL', 'HOTEL', 'TRANSPORT', 'MILEAGE', 'OTHER')),
    description      VARCHAR(500) NOT NULL,
    quantity         NUMERIC(10, 2),
    amount           NUMERIC(20, 2) NOT NULL CHECK (amount >= 0),
    vat              NUMERIC(20, 2) NOT NULL DEFAULT 0,
    over_policy      BOOLEAN NOT NULL DEFAULT FALSE,
    justification    VARCHAR(1000)
);
CREATE INDEX expense_line_report_idx ON expense_line (report_id);
