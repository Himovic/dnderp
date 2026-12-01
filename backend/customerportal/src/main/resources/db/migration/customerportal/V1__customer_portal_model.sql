-- Customer portal: explicit link between an external account and one customer (no access to another partner's
-- data); orders placed through the portal go through the sales controls (price list, discount grid, credit).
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
