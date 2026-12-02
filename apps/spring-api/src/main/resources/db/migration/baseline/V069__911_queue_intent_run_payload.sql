-- onmaru-checksum: journey-queue-intent-run-payload-v069-20261202
ALTER TABLE onmaru.journey_queue_intents
    ADD COLUMN IF NOT EXISTS exploration_id uuid REFERENCES onmaru.discovery_explorations(id),
    ADD COLUMN IF NOT EXISTS actor_key varchar,
    ADD COLUMN IF NOT EXISTS base_version integer,
    ADD COLUMN IF NOT EXISTS requested_status varchar NOT NULL DEFAULT 'QUEUED',
    ADD COLUMN IF NOT EXISTS requested_created_at timestamptz,
    ADD COLUMN IF NOT EXISTS requested_deadline_at timestamptz,
    ADD COLUMN IF NOT EXISTS generation integer,
    ADD COLUMN IF NOT EXISTS engine varchar,
    ADD COLUMN IF NOT EXISTS payload_version integer NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS request_hash varchar(128);
ALTER TABLE onmaru.journey_queue_intents
    ADD CONSTRAINT journey_queue_intents_payload_version_ck CHECK (payload_version = 1),
    ADD CONSTRAINT journey_queue_intents_request_hash_ck CHECK (request_hash IS NULL OR btrim(request_hash) <> '');
CREATE INDEX IF NOT EXISTS journey_queue_intents_exploration_idx
    ON onmaru.journey_queue_intents(exploration_id);
CREATE UNIQUE INDEX IF NOT EXISTS journey_queue_intents_request_hash_uq
    ON onmaru.journey_queue_intents(member_id, request_hash)
    WHERE request_hash IS NOT NULL;
INSERT INTO onmaru_registry.migration_version_reservations(version,reserved_for,issue_number,description)
VALUES ('069','JOURNEY_QUEUE_INTENT_RUN_PAYLOAD',911,'queue intent run payload 및 request hash');
