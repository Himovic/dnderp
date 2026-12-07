-- Proposals of the AI service: never applied without the decision of an authorised user.
CREATE TABLE suggestion (
    id                UUID PRIMARY KEY,
    company_id        UUID NOT NULL,
    kind              VARCHAR(12) NOT NULL CHECK (kind IN ('FORECAST', 'ANOMALY', 'EXTRACTION')),
    subject           VARCHAR(300) NOT NULL,
    input_summary     TEXT,
    result            TEXT NOT NULL,
    status            VARCHAR(10) NOT NULL CHECK (status IN ('PROPOSED', 'ACCEPTED', 'REJECTED')),
    created_by        VARCHAR(100) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL,
    decided_by        VARCHAR(100),
    decided_at        TIMESTAMPTZ,
    decision_comment  VARCHAR(2000),
    applied_reference VARCHAR(200)
);
CREATE INDEX suggestion_company_idx ON suggestion (company_id, created_at DESC);
CREATE INDEX suggestion_status_idx ON suggestion (status, kind);
