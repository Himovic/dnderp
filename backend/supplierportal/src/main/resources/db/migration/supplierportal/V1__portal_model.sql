-- Supplier portal: explicit link between an external account and one supplier (no access to another
-- partner's data), and invoices submitted by suppliers for recording by accounts payable.
CREATE TABLE portal_account (
    username    VARCHAR(100) PRIMARY KEY,
    company_id  UUID NOT NULL,
    partner_id  UUID NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    granted_by  VARCHAR(100) NOT NULL,
    granted_at  TIMESTAMPTZ NOT NULL,
    revoked_by  VARCHAR(100),
    revoked_at  TIMESTAMPTZ
);
CREATE INDEX portal_account_partner_idx ON portal_account (partner_id);

CREATE TABLE invoice_submission (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    partner_id      UUID NOT NULL,
    po_id           UUID NOT NULL,
    supplier_number VARCHAR(60) NOT NULL,
    invoice_date    DATE NOT NULL,
    amount          NUMERIC(20, 2) NOT NULL CHECK (amount > 0),
    document_id     UUID,
    status          VARCHAR(10) NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('SUBMITTED', 'PROCESSED', 'REJECTED')),
    submitted_by    VARCHAR(100) NOT NULL,
    submitted_at    TIMESTAMPTZ NOT NULL,
    processed_by    VARCHAR(100),
    processed_at    TIMESTAMPTZ,
    note            VARCHAR(1000),
    UNIQUE (partner_id, supplier_number)
);
CREATE INDEX invoice_submission_status_idx ON invoice_submission (company_id, status);
