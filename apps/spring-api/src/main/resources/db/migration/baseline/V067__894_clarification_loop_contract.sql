-- #894: durable clarification contract and answer provenance.
ALTER TABLE onmaru.discovery_turns ADD COLUMN IF NOT EXISTS clarification jsonb, ADD COLUMN IF NOT EXISTS decision varchar(32), ADD COLUMN IF NOT EXISTS loop_round integer NOT NULL DEFAULT 0;
ALTER TABLE onmaru.discovery_runs ADD COLUMN IF NOT EXISTS loop_round integer NOT NULL DEFAULT 0;
ALTER TABLE onmaru.discovery_turns ADD CONSTRAINT discovery_turns_loop_round_ck CHECK (loop_round BETWEEN 0 AND 5);
