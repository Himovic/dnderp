-- Phase 11: interface indicators (error rate, volume) on the IT dashboard. A module's KPIs not yet published when the
-- dashboards were created are added here; the composition stays editable in the BI settings.
INSERT INTO dashboard_kpi (dashboard_id, kpi_code, seq, default_dimension)
SELECT d.id, v.kpi, v.seq, v.dim FROM dashboard d JOIN (VALUES
  ('DSI', 'INT_ERROR_RATE', 3, 'INTERFACE'), ('DSI', 'INT_MESSAGES', 4, 'INTERFACE'))
  AS v(dash, kpi, seq, dim) ON v.dash = d.code
WHERE NOT EXISTS (SELECT 1 FROM dashboard_kpi x WHERE x.dashboard_id = d.id AND x.kpi_code = v.kpi);
