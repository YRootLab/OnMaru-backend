-- onmaru-checksum: clarification-loop-contract-v067-20261202
-- onmaru-checksum: clarification-loop-contract-v070-20261202
-- #894: durable clarification contract and answer provenance.
ALTER TABLE onmaru.discovery_turns ADD COLUMN IF NOT EXISTS clarification jsonb, ADD COLUMN IF NOT EXISTS decision varchar(32), ADD COLUMN IF NOT EXISTS loop_round integer NOT NULL DEFAULT 0;
ALTER TABLE onmaru.discovery_runs ADD COLUMN IF NOT EXISTS loop_round integer NOT NULL DEFAULT 0;
ALTER TABLE onmaru.discovery_turns ADD CONSTRAINT discovery_turns_loop_round_ck CHECK (loop_round BETWEEN 0 AND 5);
INSERT INTO onmaru_registry.migration_version_reservations(version,reserved_for,issue_number,description)
VALUES ('070','JOURNEY_CLARIFICATION_LOOP',894,'Durable clarification contract, answer compatibility, and loop round');
