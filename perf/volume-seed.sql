-- D&D ERP — volume data set for performance tests (fictitious, never on a production database).
-- Adds :years years of item, partner and audit volume to a TEST database so that list, search and dashboard queries run
-- on a realistic number of rows, then refreshes the planner statistics.
--   psql -v years=3 -v company="'<company uuid>'" -f perf/volume-seed.sql dd_erp
\set ON_ERROR_STOP on
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM platform.deployment WHERE environment = 'PROD') THEN
    RAISE EXCEPTION 'volume seed refused on a production database';
  END IF;
END $$;

-- items: a catalogue of several thousand references for the company (list, search and trigram index)
INSERT INTO masterdata.item (id, company_id, code, name_fr, name_ar, item_type, stock_uom, sales_uom, weight_uom,
                             catch_weight, storage_condition, lot_managed, status, created_at, created_by, updated_at,
                             updated_by)
SELECT gen_random_uuid(), CAST(:company AS UUID), 'PERF-' || lpad(g::text, 6, '0'), 'Article de charge ' || g,
       'صنف ' || g, 'FINISHED', 'KG', 'KG', 'KG', (g % 3 = 0), 'FROZEN', TRUE, 'ACTIVE', now(), 'perf', now(), 'perf'
FROM generate_series(1, 5000 * :years) g
ON CONFLICT (company_id, code) DO NOTHING;

ANALYZE masterdata.item;
