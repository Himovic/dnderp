-- Document register of a company, newest first (GED screen).
CREATE INDEX document_company_created_idx ON document (company_id, created_at DESC);
