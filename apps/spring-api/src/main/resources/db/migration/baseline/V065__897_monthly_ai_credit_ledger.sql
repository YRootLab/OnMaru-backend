-- onmaru-checksum: monthly-ai-credit-ledger-v065-20261201
CREATE TABLE onmaru.journey_ai_credit_period (
    member_id varchar NOT NULL, period date NOT NULL, charged_count integer NOT NULL DEFAULT 0,
    reserved_count integer NOT NULL DEFAULT 0, PRIMARY KEY(member_id, period),
    CHECK (charged_count >= 0 AND reserved_count >= 0 AND charged_count + reserved_count <= 20)
);
CREATE TABLE onmaru.journey_ai_credit_ledger (
    id uuid PRIMARY KEY, member_id varchar NOT NULL, period date NOT NULL, request_id varchar NOT NULL,
    idempotency_key varchar NOT NULL, state varchar NOT NULL CHECK(state IN ('RESERVED','CHARGED','RELEASED')),
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(member_id, idempotency_key)
);
CREATE INDEX journey_ai_credit_ledger_retention_idx ON onmaru.journey_ai_credit_ledger(created_at);
INSERT INTO onmaru_registry.migration_version_reservations(version,reserved_for,issue_number,description)
VALUES ('065','MONTHLY_AI_CREDIT_LEDGER',897,'월 20회 KST 크레딧 원장 및 멱등 예약(최소 31일 보존)');
