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

ALTER TABLE onmaru.operations_admission_reservations
    ADD COLUMN refund_eligible boolean NOT NULL DEFAULT true,
    ADD COLUMN expires_at timestamptz NOT NULL DEFAULT (clock_timestamp() + interval '5 minutes');

-- Legacy runs release their existing slot once; their original usage window is unknown, so no retrospective refund.
INSERT INTO onmaru.operations_admission_reservations(id, run_id, scope_key, window_start, active_slot, refund_eligible)
SELECT id, id, scope_key, window_start, true, false
FROM (
    SELECT r.id, a.scope_key, a.window_start, a.active_count,
           row_number() OVER (PARTITION BY a.scope_key ORDER BY r.created_at, r.id) AS slot_number
    FROM onmaru.discovery_runs r
    JOIN onmaru.operations_admission a
      ON a.scope_key = 'journey.ai:MEMBER:' || regexp_replace(r.actor_key, '^(actor:)?member:', '', 'i')
    WHERE r.status IN ('QUEUED', 'RUNNING') AND r.actor_key ~* '^(actor:)?member:'
) legacy WHERE slot_number <= active_count
ON CONFLICT DO NOTHING;

-- Serialize run creation with orphan compensation, including creation on another process.
CREATE FUNCTION onmaru.guard_ai_admission_reservation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE reservation onmaru.operations_admission_reservations%ROWTYPE;
BEGIN
    SELECT * INTO reservation FROM onmaru.operations_admission_reservations WHERE run_id = NEW.id FOR UPDATE;
    IF FOUND AND (reservation.settled_at IS NOT NULL OR reservation.expires_at <= clock_timestamp()) THEN
        RAISE EXCEPTION 'AI admission reservation is no longer available' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER discovery_runs_admission_reservation_guard BEFORE INSERT ON onmaru.discovery_runs
FOR EACH ROW EXECUTE FUNCTION onmaru.guard_ai_admission_reservation();
