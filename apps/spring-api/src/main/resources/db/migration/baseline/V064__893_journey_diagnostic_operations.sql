-- onmaru-checksum: journey-diagnostic-operations-v064-20261201
-- Global received-time cohort/keyset scans; existing indexes are exploration-scoped.
CREATE INDEX discovery_turns_created_id_idx ON onmaru.discovery_turns(created_at DESC,id DESC);
CREATE TABLE onmaru.journey_diagnostic_aggregates (
    bucket_start timestamptz NOT NULL,
    bucket_kind varchar NOT NULL CHECK(bucket_kind IN ('HOUR','DAY')),
    metrics jsonb NOT NULL CHECK(jsonb_typeof(metrics)='object'),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY(bucket_start,bucket_kind)
);
CREATE TABLE onmaru.journey_diagnostic_alerts (
    id uuid PRIMARY KEY,
    window_start timestamptz NOT NULL,
    rule varchar NOT NULL CHECK(rule IN ('NON_ANSWER_PROXY_RATE','ANSWER_PROXY_RATE_DROP','BACKEND_P95_MS','PROVIDER_ERROR_RATE')),
    policy_version varchar(64) NOT NULL,
    metrics jsonb NOT NULL CHECK(jsonb_typeof(metrics)='object'),
    state varchar NOT NULL DEFAULT 'PENDING' CHECK(state IN ('PENDING','CLAIMED','DELIVERED','DEAD')),
    attempts integer NOT NULL DEFAULT 0 CHECK(attempts BETWEEN 0 AND 5),
    lease_token uuid,
    lease_until timestamptz,
    next_attempt_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    delivered_at timestamptz,
    UNIQUE(window_start,rule,policy_version),
    CHECK ((state='CLAIMED') = (lease_token IS NOT NULL AND lease_until IS NOT NULL))
);
CREATE INDEX journey_diagnostic_alerts_pending_idx ON onmaru.journey_diagnostic_alerts(next_attempt_at) WHERE state IN ('PENDING','CLAIMED');
-- Local, durable idempotent receiver; no external channel or network delivery.
CREATE TABLE onmaru.journey_diagnostic_local_receipts (
    alert_id uuid PRIMARY KEY REFERENCES onmaru.journey_diagnostic_alerts(id) ON DELETE CASCADE,
    received_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
INSERT INTO onmaru_registry.migration_version_reservations(version,reserved_for,issue_number,description)
VALUES ('064','JOURNEY_DIAGNOSTIC_OPERATIONS',893,'운영자 진단 집계 및 개인정보 없는 로컬 알림 outbox');
