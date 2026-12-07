-- Phase 12 (performance): the item and partner searches compare lower(code) / lower(name) with a substring
-- (ItemRepository, PartnerRepository); trigram indexes on these expressions let PostgreSQL answer them with a bitmap
-- index scan instead of a sequential scan of the catalogue (docs/performance.md).
CREATE INDEX IF NOT EXISTS item_code_lower_trgm_idx ON item USING gin (lower(code) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS item_name_lower_trgm_idx ON item USING gin (lower(name_fr) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS partner_code_lower_trgm_idx ON partner USING gin (lower(code) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS partner_name_lower_trgm_idx ON partner USING gin (lower(legal_name) public.gin_trgm_ops);
