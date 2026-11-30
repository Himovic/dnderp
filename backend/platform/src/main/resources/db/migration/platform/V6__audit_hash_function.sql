-- Canonical hash of an audit entry (computed in the database so that insert and verification agree on the
-- exact JSONB text representation).
CREATE FUNCTION audit_hash(p_prev VARCHAR(64), p_id UUID, p_occurred_at TIMESTAMPTZ, p_actor VARCHAR,
                           p_module VARCHAR, p_entity_type VARCHAR, p_entity_id VARCHAR, p_action VARCHAR,
                           p_before JSONB, p_after JSONB, p_diff JSONB, p_reason VARCHAR)
RETURNS VARCHAR(64) LANGUAGE sql IMMUTABLE AS $$
  SELECT encode(sha256(convert_to(
      p_prev || '|' || p_id::text || '|' ||
      to_char(p_occurred_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US') || '|' ||
      p_actor || '|' || p_module || '|' || p_entity_type || '|' || p_entity_id || '|' || p_action || '|' ||
      coalesce(p_before::text, '') || '|' || coalesce(p_after::text, '') || '|' ||
      coalesce(p_diff::text, '') || '|' || coalesce(p_reason, ''), 'UTF8')), 'hex')
$$;
