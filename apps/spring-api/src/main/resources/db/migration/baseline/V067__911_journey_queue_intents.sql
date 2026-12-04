-- onmaru-checksum: journey-queue-intents-v067-20261202
CREATE TABLE onmaru.journey_queue_intents (
    id uuid PRIMARY KEY,
    run_id uuid UNIQUE REFERENCES onmaru.discovery_runs(id) ON DELETE CASCADE,
    member_id varchar NOT NULL,
    request_id varchar NOT NULL,
    idempotency_key varchar NOT NULL,
    monthly_ledger_id uuid REFERENCES onmaru.journey_ai_credit_ledger(id),
    state varchar NOT NULL CHECK (state IN ('RESERVED','ENQUEUED','CONSUMED','FAILED')),
    attempt integer NOT NULL DEFAULT 0 CHECK (attempt >= 0),
    lease_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(member_id, idempotency_key),
    UNIQUE(member_id, request_id)
);
CREATE INDEX journey_queue_intents_recovery_idx
    ON onmaru.journey_queue_intents(state, lease_until);
INSERT INTO onmaru_registry.migration_version_reservations(version,reserved_for,issue_number,description)
VALUES ('067','JOURNEY_QUEUE_INTENTS',911,'여정 queue intent/run linkage 및 멱등 상태');
