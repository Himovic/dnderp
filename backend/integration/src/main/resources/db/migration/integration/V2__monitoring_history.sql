-- Monitoring history (EXT-0420): every supervision pass and the hourly health of every interface are kept.
CREATE TABLE monitor_run (
    id            UUID PRIMARY KEY,
    started_at    TIMESTAMPTZ NOT NULL,
    duration_ms   BIGINT NOT NULL,
    raised        INTEGER NOT NULL,
    resolved      INTEGER NOT NULL,
    open_incidents BIGINT NOT NULL,
    backlog       BIGINT NOT NULL,
    triggered_by  VARCHAR(100) NOT NULL
);
CREATE INDEX monitor_run_time_idx ON monitor_run (started_at DESC);

CREATE TABLE health_snapshot (
    interface_code VARCHAR(60) NOT NULL,
    hour           TIMESTAMPTZ NOT NULL,
    messages       BIGINT NOT NULL,
    errors         BIGINT NOT NULL,
    backlog        BIGINT NOT NULL,
    open_incidents BIGINT NOT NULL,
    health         VARCHAR(10) NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (interface_code, hour)
);
CREATE INDEX health_snapshot_hour_idx ON health_snapshot (hour DESC);
CREATE INDEX incident_interface_idx ON incident (interface_code, raised_at DESC);
