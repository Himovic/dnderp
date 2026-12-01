-- CRM: opportunities with a parameterised pipeline, planned activities, conversion into a customer
-- (partner created in draft and validated by its data owner).
CREATE TABLE opportunity (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL,
    number          VARCHAR(40) NOT NULL,
    title           VARCHAR(300) NOT NULL,
    prospect_name   VARCHAR(300) NOT NULL,
    contact_name    VARCHAR(200),
    email           VARCHAR(200),
    phone           VARCHAR(50),
    source          VARCHAR(40),
    stage           VARCHAR(20) NOT NULL DEFAULT 'LEAD'
        CHECK (stage IN ('LEAD', 'QUALIFIED', 'PROPOSAL', 'NEGOTIATION', 'WON', 'LOST')),
    amount          NUMERIC(20, 2) NOT NULL DEFAULT 0,
    probability     INTEGER NOT NULL DEFAULT 10 CHECK (probability BETWEEN 0 AND 100),
    expected_close  DATE,
    owner           VARCHAR(100) NOT NULL,
    partner_id      UUID,
    qualification   VARCHAR(2000),
    lost_reason     VARCHAR(1000),
    created_at      TIMESTAMPTZ NOT NULL,
    closed_at       TIMESTAMPTZ,
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (company_id, number)
);
CREATE INDEX opportunity_stage_idx ON opportunity (company_id, stage, expected_close);
CREATE INDEX opportunity_owner_idx ON opportunity (company_id, owner);

CREATE TABLE activity (
    id              UUID PRIMARY KEY,
    opportunity_id  UUID NOT NULL REFERENCES opportunity (id),
    kind            VARCHAR(10) NOT NULL CHECK (kind IN ('CALL', 'MEETING', 'EMAIL', 'VISIT', 'TASK')),
    subject         VARCHAR(300) NOT NULL,
    due_at          TIMESTAMPTZ NOT NULL,
    owner           VARCHAR(100) NOT NULL,
    done_at         TIMESTAMPTZ,
    outcome         VARCHAR(2000),
    created_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX activity_due_idx ON activity (owner, done_at, due_at);

CREATE TABLE stage_history (
    id              UUID PRIMARY KEY,
    opportunity_id  UUID NOT NULL REFERENCES opportunity (id),
    from_stage      VARCHAR(20),
    to_stage        VARCHAR(20) NOT NULL,
    changed_by      VARCHAR(100) NOT NULL,
    changed_at      TIMESTAMPTZ NOT NULL,
    comment         VARCHAR(1000)
);
