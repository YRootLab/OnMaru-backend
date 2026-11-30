-- onmaru-checksum: ai-admission-reservations-v062-20261130
CREATE TABLE onmaru.operations_admission_reservations (
    id uuid PRIMARY KEY,
    scope_key varchar NOT NULL REFERENCES onmaru.operations_admission(scope_key),
    window_start timestamptz NOT NULL,
    active_slot boolean NOT NULL,
    run_id uuid UNIQUE,
    settled_at timestamptz,
    refunded boolean,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((settled_at IS NULL) = (refunded IS NULL))
);
CREATE INDEX operations_admission_reservations_pending_idx
    ON onmaru.operations_admission_reservations(run_id) WHERE settled_at IS NULL;
INSERT INTO onmaru_registry.migration_version_reservations(version, reserved_for, issue_number, description)
VALUES ('062', 'AI_ADMISSION_RESERVATIONS', 891, '실행별 사용량 예약 및 멱등 반환');
